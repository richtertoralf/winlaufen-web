package de.winlaufen.web.bridge.source.winlaufen;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

/**
 * #26: records the WinLaufen stream of every connection unchanged, so an unexplained telegram on a
 * competition day can be traced afterwards and the stream replayed as a test source.
 *
 * <p>Each connection gets two files: {@code winlaufen-<UTC time>.bin} with the received bytes from
 * the first one ({@code aced0005}), in the same form as the protocol fixtures, and beside it
 * {@code .times} with one line per read: the bytes received so far and the receive time. A
 * recording always starts with its connection and is never split, because a part without the start
 * of the Java serialization stream cannot be read.
 *
 * <p>All recordings together stay below {@link #LIMIT_BYTES}: the oldest finished ones are deleted
 * for room, and a running one that alone no longer fits ends there. Recording never disturbs the
 * source: a failure to write ends the recording and is reported, the connection goes on.
 *
 * <p>The files hold the participant data from WinLaufen, so only the bridge's account may read them:
 * with POSIX rights the directory gets {@code rwx------} and the files {@code rw-------}. Windows has
 * no POSIX rights; there they inherit the rights of the data folder.
 */
public final class StreamRecorder {
    /** Bridge system property naming the directory; without it the directory is beside the config. */
    public static final String DIRECTORY_PROPERTY = "winlaufen.bridge.recordings";

    /** Room for all recordings together. */
    public static final long LIMIT_BYTES = 1L << 30;

    static final String PREFIX = "winlaufen-";
    static final String STREAM_SUFFIX = ".bin";
    static final String TIMES_SUFFIX = ".times";
    static final String TIMES_HEADER = "# bytes-received receive-time-utc\n";

    private static final System.Logger LOG = System.getLogger(StreamRecorder.class.getName());
    private static final DateTimeFormatter NAME_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss.SSS'Z'").withZone(ZoneOffset.UTC);

    private final Path directory;
    private final long limitBytes;
    private final Clock clock;
    private boolean enabled;
    private Recording current;
    private String problem;

    public StreamRecorder(Path directory) {
        this(directory, LIMIT_BYTES, Clock.systemUTC());
    }

    StreamRecorder(Path directory, long limitBytes, Clock clock) {
        this.directory = directory;
        this.limitBytes = limitBytes;
        this.clock = clock;
    }

    /** The directory from {@link #DIRECTORY_PROPERTY}, otherwise {@code recordings} beside the config. */
    public static Path directoryFor(Path configPath) {
        String configured = System.getProperty(DIRECTORY_PROPERTY);
        if (configured != null && !configured.isBlank()) return Path.of(configured);
        return configPath.toAbsolutePath().resolveSibling("recordings");
    }

    public Path directory() {
        return directory;
    }

    public synchronized boolean enabled() {
        return enabled;
    }

    /** Switching off ends the running recording at once; switching on takes effect with the next connection. */
    public synchronized void enabled(boolean value) {
        enabled = value;
        problem = null;
        if (!value && current != null) current.finish();
    }

    /** File name of the running recording, {@code null} when none runs. */
    public synchronized String current() {
        return current == null ? null : current.name;
    }

    /** Why the last recording ended early or could not start, {@code null} otherwise. */
    public synchronized String problem() {
        return problem;
    }

    /**
     * Starts the recording of a new connection, if recording is on, and returns the stream the
     * connection is read through. With recording off, or when it cannot start, that is {@code input}
     * itself.
     */
    public synchronized InputStream record(InputStream input) {
        if (current != null) current.finish();
        if (!enabled) return input;
        try {
            current = new Recording(Files.createDirectories(directory, ownerOnly(directory, "rwx------")));
            problem = null;
            return new Tee(input, current);
        } catch (IOException | RuntimeException failure) {
            stopped(null, "Aufzeichnung nicht möglich: " + failure.getMessage());
            return input;
        }
    }

    /** Ends the recording of the connection that just ended. */
    public synchronized void connectionEnded() {
        if (current != null) current.finish();
    }

    /**
     * Where the recording of this connection stands, for a log line; {@code null} while nothing is
     * recorded. The reader may have buffered ahead, so an object found there lies before this byte.
     */
    public synchronized String position() {
        return current == null ? null : current.name + STREAM_SUFFIX + ", gelesen bis Byte " + current.bytes;
    }

    private void stopped(Recording recording, String why) {
        problem = why;
        LOG.log(System.Logger.Level.WARNING, why);
        if (recording != null) recording.finish();
    }

    private synchronized void written(Recording recording, byte[] data, int offset, int length) {
        if (recording != current || length <= 0) return;
        Instant received = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        byte[] line = (recording.bytes + length + " " + received + "\n").getBytes(StandardCharsets.US_ASCII);
        try {
            if (!roomFor(recording, length + line.length)) {
                stopped(recording, "Aufzeichnung beendet: Grenze von " + sizeText(limitBytes)
                        + " erreicht (" + recording.name + ")");
                return;
            }
            recording.stream.write(data, offset, length);
            recording.times.write(line);
            recording.bytes += length;
            recording.size += length + line.length;
        } catch (IOException failure) {
            stopped(recording, "Aufzeichnung beendet: " + failure.getMessage());
        }
    }

    /**
     * Makes room by deleting the oldest finished recordings; false when even that is not enough.
     * The directory is read only when the known sizes no longer fit.
     */
    private boolean roomFor(Recording recording, long more) throws IOException {
        if (recording.others + recording.size + more <= limitBytes) return true;
        TreeMap<String, Long> finished = finishedRecordings(recording.name);
        long others = 0;
        for (long size : finished.values()) others += size;
        while (others + recording.size + more > limitBytes && !finished.isEmpty()) {
            var oldest = finished.pollFirstEntry();
            Files.deleteIfExists(directory.resolve(oldest.getKey() + STREAM_SUFFIX));
            Files.deleteIfExists(directory.resolve(oldest.getKey() + TIMES_SUFFIX));
            others -= oldest.getValue();
            LOG.log(System.Logger.Level.INFO, "Älteste Aufzeichnung gelöscht: " + oldest.getKey());
        }
        recording.others = others;
        return others + recording.size + more <= limitBytes;
    }

    private static String sizeText(long bytes) {
        if (bytes % (1L << 30) == 0) return (bytes >> 30) + " GiB";
        if (bytes % (1L << 20) == 0) return (bytes >> 20) + " MiB";
        return bytes + " Bytes";
    }

    /** Size of every finished recording in the directory by its name, oldest first. */
    private TreeMap<String, Long> finishedRecordings(String running) throws IOException {
        TreeMap<String, Long> found = new TreeMap<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, PREFIX + "*")) {
            for (Path file : files) {
                String name = file.getFileName().toString();
                String base = name.endsWith(STREAM_SUFFIX) ? name.substring(0, name.length() - STREAM_SUFFIX.length())
                        : name.endsWith(TIMES_SUFFIX) ? name.substring(0, name.length() - TIMES_SUFFIX.length())
                        : null;
                if (base == null || base.equals(running) || !Files.isRegularFile(file)) continue;
                found.merge(base, Files.size(file), Long::sum);
            }
        }
        return found;
    }

    private static OutputStream create(Path file) throws IOException {
        return Channels.newOutputStream(Files.newByteChannel(file,
                Set.of(StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE),
                ownerOnly(file, "rw-------")));
    }

    /** The rights for the bridge's account alone, where the file system has POSIX rights. */
    private static FileAttribute<?>[] ownerOnly(Path path, String permissions) {
        if (!path.getFileSystem().supportedFileAttributeViews().contains("posix")) return new FileAttribute<?>[0];
        return new FileAttribute<?>[] {PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(permissions))};
    }

    /** One connection's recording. Guarded by the recorder. */
    private final class Recording {
        final String name;
        final OutputStream stream;
        final OutputStream times;
        long bytes;
        long size;
        /** Size of the finished recordings beside this one, as last read from the directory. */
        long others;
        boolean finished;

        Recording(Path directory) throws IOException {
            String base = PREFIX + NAME_TIME.format(clock.instant());
            String name = base;
            for (int n = 2; Files.exists(directory.resolve(name + STREAM_SUFFIX)); n++) {
                name = base + "-" + n;
            }
            this.name = name;
            // Read before any file is opened, so a failure here leaves nothing open behind.
            for (long finishedSize : finishedRecordings(name).values()) others += finishedSize;
            this.stream = create(directory.resolve(name + STREAM_SUFFIX));
            OutputStream index;
            try {
                index = create(directory.resolve(name + TIMES_SUFFIX));
                index.write(TIMES_HEADER.getBytes(StandardCharsets.US_ASCII));
            } catch (IOException failure) {
                stream.close();
                Files.deleteIfExists(directory.resolve(name + STREAM_SUFFIX));
                throw failure;
            }
            this.times = index;
            this.size = TIMES_HEADER.length();
        }

        /** Closes both files; a recording without a single byte leaves nothing behind. */
        void finish() {
            if (finished) return;
            finished = true;
            if (current == this) current = null;
            List<IOException> failures = new ArrayList<>();
            for (OutputStream file : List.of(stream, times)) {
                try { file.close(); } catch (IOException failure) { failures.add(failure); }
            }
            if (bytes == 0) {
                try {
                    Files.deleteIfExists(directory.resolve(name + STREAM_SUFFIX));
                    Files.deleteIfExists(directory.resolve(name + TIMES_SUFFIX));
                } catch (IOException failure) { failures.add(failure); }
            }
            if (!failures.isEmpty()) {
                LOG.log(System.Logger.Level.WARNING, "Aufzeichnung " + name + " nicht sauber geschlossen: "
                        + failures.getFirst().getMessage());
            }
        }
    }

    /** Passes everything through unchanged and hands each read to the recording. */
    private final class Tee extends FilterInputStream {
        private final Recording recording;

        Tee(InputStream input, Recording recording) {
            super(input);
            this.recording = recording;
        }

        @Override public int read() throws IOException {
            int value = super.read();
            if (value >= 0) written(recording, new byte[] {(byte) value}, 0, 1);
            return value;
        }

        @Override public int read(byte[] buffer, int offset, int length) throws IOException {
            int count = super.read(buffer, offset, length);
            if (count > 0) written(recording, buffer, offset, count);
            return count;
        }

        @Override public long skip(long count) throws IOException {
            // Skipped bytes must still reach the recording, so they are read like any other.
            byte[] buffer = new byte[(int) Math.min(count, 8192)];
            int read = read(buffer, 0, buffer.length);
            return Math.max(read, 0);
        }

        @Override public boolean markSupported() {
            return false;
        }
    }
}
