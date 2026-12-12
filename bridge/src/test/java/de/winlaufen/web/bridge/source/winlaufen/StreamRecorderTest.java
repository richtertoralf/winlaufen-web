package de.winlaufen.web.bridge.source.winlaufen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** #26: the recording of the WinLaufen stream, without a socket. */
class StreamRecorderTest {

    private static final Instant START = Instant.parse("2026-12-12T09:00:00Z");

    @TempDir
    Path temp;

    @Test
    void switchedOffNothingIsWrittenAndTheStreamPassesUntouched() throws Exception {
        Path directory = temp.resolve("recordings");
        StreamRecorder recorder = new StreamRecorder(directory);
        InputStream source = new ByteArrayInputStream(new byte[] {1, 2, 3});

        assertSame(source, recorder.record(source));
        assertEquals(3, source.readAllBytes().length);
        recorder.connectionEnded();

        assertFalse(Files.exists(directory), "no directory while recording is off");
        assertNull(recorder.current());
        assertNull(recorder.problem());
    }

    @Test
    void aRecordingHoldsTheUnchangedBytesAndWhenEachPartArrived() throws Exception {
        MutableClock clock = new MutableClock(START);
        StreamRecorder recorder = new StreamRecorder(temp, StreamRecorder.LIMIT_BYTES, clock);
        recorder.enabled(true);
        byte[] sent = bytes(700);

        InputStream input = recorder.record(new ByteArrayInputStream(sent));
        String name = recorder.current();
        assertEquals("winlaufen-20261212T090000.000Z", name);
        byte[] buffer = new byte[300];
        assertEquals(300, input.read(buffer, 0, 300));
        clock.advanceMillis(1_250);
        assertEquals(300, input.read(buffer, 0, 300));
        clock.advanceMillis(40);
        assertEquals(100, input.read(buffer, 0, 300));
        assertEquals(name + ".bin, gelesen bis Byte 700", recorder.position());
        recorder.connectionEnded();

        assertNull(recorder.current());
        assertArrayEquals(sent, Files.readAllBytes(temp.resolve(name + ".bin")));
        assertEquals(List.of(
                "# bytes-received receive-time-utc",
                "300 2026-12-12T09:00:00Z",
                "600 2026-12-12T09:00:01.250Z",
                "700 2026-12-12T09:00:01.290Z"), Files.readAllLines(temp.resolve(name + ".times")));
    }

    @Test
    void onlyTheBridgesAccountCanReadARecording() throws Exception {
        assumeTrue(temp.getFileSystem().supportedFileAttributeViews().contains("posix"), "POSIX rights only");
        Path directory = temp.resolve("recordings");
        StreamRecorder recorder = new StreamRecorder(directory);
        recorder.enabled(true);

        recorder.record(new ByteArrayInputStream(bytes(10))).readAllBytes();
        String name = recorder.current();
        recorder.connectionEnded();

        assertEquals("rwx------", rights(directory));
        assertEquals("rw-------", rights(directory.resolve(name + ".bin")));
        assertEquals("rw-------", rights(directory.resolve(name + ".times")));
    }

    @Test
    void aConnectionWithoutBytesLeavesNothingBehind() throws Exception {
        StreamRecorder recorder = new StreamRecorder(temp, StreamRecorder.LIMIT_BYTES, new MutableClock(START));
        recorder.enabled(true);
        recorder.record(new ByteArrayInputStream(new byte[0])).readAllBytes();
        recorder.connectionEnded();

        assertEquals(List.of(), files(temp));
    }

    @Test
    void switchingOffEndsTheRecordingAtOnceWhileTheStreamGoesOn() throws Exception {
        StreamRecorder recorder = new StreamRecorder(temp, StreamRecorder.LIMIT_BYTES, new MutableClock(START));
        recorder.enabled(true);
        byte[] sent = bytes(200);
        InputStream input = recorder.record(new ByteArrayInputStream(sent));
        String name = recorder.current();
        assertEquals(100, input.read(new byte[100], 0, 100));

        recorder.enabled(false);
        assertNull(recorder.current());
        assertEquals(100, input.read(new byte[100], 0, 100), "the connection is read on");

        assertArrayEquals(Arrays.copyOf(sent, 100), Files.readAllBytes(temp.resolve(name + ".bin")));
        assertNull(recorder.position());
    }

    @Test
    void theOldestRecordingsMakeRoomAndARunningOneThatAloneNoLongerFitsEnds() throws Exception {
        MutableClock clock = new MutableClock(START);
        StreamRecorder recorder = new StreamRecorder(temp, 1_000, clock);
        recorder.enabled(true);
        String oldest = recordConnection(recorder, 300);
        clock.advanceMillis(60_000);
        String older = recordConnection(recorder, 300);
        clock.advanceMillis(60_000);

        InputStream input = recorder.record(new ByteArrayInputStream(bytes(1_200)));
        String running = recorder.current();
        assertEquals(300, input.read(new byte[300], 0, 300));
        assertFalse(Files.exists(temp.resolve(oldest + ".bin")), "the oldest made room");
        assertFalse(Files.exists(temp.resolve(oldest + ".times")));
        assertTrue(Files.exists(temp.resolve(older + ".bin")));

        assertEquals(300, input.read(new byte[300], 0, 300));
        assertFalse(Files.exists(temp.resolve(older + ".bin")), "the next oldest made room");
        assertEquals(running, recorder.current());

        assertEquals(600, input.read(new byte[600], 0, 600), "the stream is read on");
        assertNull(recorder.current(), "alone it no longer fits");
        assertEquals("Aufzeichnung beendet: Grenze von 1000 Bytes erreicht (" + running + ")", recorder.problem());
        assertEquals(600, Files.size(temp.resolve(running + ".bin")), "what fitted stays");
        assertTrue(directorySize(temp) <= 1_000);

        recorder.enabled(true);
        assertNull(recorder.problem(), "switching anew clears the note");
    }

    @Test
    void theDirectoryComesFromThePropertyOtherwiseItIsBesideTheConfig() {
        Path config = temp.resolve("etc").resolve("bridge.properties");
        String previous = System.getProperty(StreamRecorder.DIRECTORY_PROPERTY);
        try {
            System.clearProperty(StreamRecorder.DIRECTORY_PROPERTY);
            assertEquals(temp.resolve("etc").resolve("recordings"), StreamRecorder.directoryFor(config));
            System.setProperty(StreamRecorder.DIRECTORY_PROPERTY, temp.resolve("state").toString());
            assertEquals(temp.resolve("state"), StreamRecorder.directoryFor(config));
        } finally {
            if (previous == null) System.clearProperty(StreamRecorder.DIRECTORY_PROPERTY);
            else System.setProperty(StreamRecorder.DIRECTORY_PROPERTY, previous);
        }
    }

    private static String recordConnection(StreamRecorder recorder, int size) throws Exception {
        InputStream input = recorder.record(new ByteArrayInputStream(bytes(size)));
        String name = recorder.current();
        input.readAllBytes();
        recorder.connectionEnded();
        return name;
    }

    private static byte[] bytes(int size) {
        byte[] value = new byte[size];
        for (int i = 0; i < size; i++) value[i] = (byte) (i * 31 + 7);
        return value;
    }

    private static String rights(Path path) throws Exception {
        return PosixFilePermissions.toString(Files.getPosixFilePermissions(path));
    }

    private static List<String> files(Path directory) throws Exception {
        try (Stream<Path> listed = Files.list(directory)) {
            return listed.map(path -> path.getFileName().toString()).sorted().toList();
        }
    }

    private static long directorySize(Path directory) throws Exception {
        try (Stream<Path> listed = Files.list(directory)) {
            long total = 0;
            for (Path file : listed.toList()) total += Files.size(file);
            return total;
        }
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant start) { now = start; }

        void advanceMillis(long millis) { now = now.plusMillis(millis); }

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }
}
