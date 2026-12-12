import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * #26: plays a recording of the WinLaufen Sprecher-PC stream as a stand-in for WinLaufen, so a
 * bridge reads it like the original. The bridge itself has no replay mode.
 *
 * <p>Every connection gets the recording from its first byte, as WinLaufen sends a new receiver the
 * stream from the start. With a {@code .times} file beside the recording (written by the bridge's
 * recording) the bytes keep their original spacing; otherwise they go out at a steady rate. After
 * the last byte the connection stays open until the client closes it, like WinLaufen without input.
 *
 * <pre>
 * java devtools/WinLaufenReplay.java RECORDING.bin [--port 4444] [--bind 127.0.0.1]
 *      [--speed 1] [--rate 2048] [--once]
 * </pre>
 *
 * <ul>
 *   <li>{@code --speed F}: plays the recorded spacing F times faster;</li>
 *   <li>{@code --rate N}: N bytes per second instead of the recorded spacing, 0 as fast as possible;
 *       without a {@code .times} file 2048;</li>
 *   <li>{@code --bind}: the address to listen on; 0.0.0.0 serves other computers too;</li>
 *   <li>{@code --once}: ends after the first connection.</li>
 * </ul>
 */
public class WinLaufenReplay {
    static final int DEFAULT_RATE = 2048;
    static final int CHUNK = 256;

    record Step(long end, Duration at) { }

    public static void main(String[] args) throws Exception {
        Path recording = null;
        int port = 4444;
        String bind = "127.0.0.1";
        double speed = 1;
        Integer rate = null;
        boolean once = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--port" -> port = Integer.parseInt(value(args, ++i));
                case "--bind" -> bind = value(args, ++i);
                case "--speed" -> speed = Double.parseDouble(value(args, ++i));
                case "--rate" -> rate = Integer.parseInt(value(args, ++i));
                case "--once" -> once = true;
                default -> {
                    if (args[i].startsWith("--") || recording != null) usage("Unbekannte Angabe: " + args[i]);
                    recording = Path.of(args[i]);
                }
            }
        }
        if (recording == null) usage("Keine Aufzeichnung angegeben");
        if (speed <= 0) usage("--speed muss größer als 0 sein");
        if (rate != null && rate < 0) usage("--rate darf nicht negativ sein");
        byte[] stream = Files.readAllBytes(recording);
        Path timesFile = timesBeside(recording);
        List<Step> steps;
        if (rate == null && Files.exists(timesFile)) {
            steps = steps(timesFile, stream.length, speed);
            System.out.printf("Aufzeichnung %s: %d Bytes, Zeiten aus %s, Tempo %sx%n",
                    recording, stream.length, timesFile.getFileName(), speed);
        } else {
            int bytesPerSecond = rate == null ? DEFAULT_RATE : rate;
            steps = steady(stream.length, bytesPerSecond);
            System.out.printf("Aufzeichnung %s: %d Bytes, gleichmäßig mit %s%n", recording, stream.length,
                    bytesPerSecond == 0 ? "voller Geschwindigkeit" : bytesPerSecond + " Bytes/s");
        }
        try (ServerSocket server = new ServerSocket()) {
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(InetAddress.getByName(bind), port));
            System.out.printf("Wartet auf %s:%d%n", bind, server.getLocalPort());
            do {
                Socket connection = server.accept();
                if (once) {
                    play(connection, stream, steps);
                } else {
                    Thread.ofVirtual().start(() -> play(connection, stream, steps));
                }
            } while (!once);
        }
    }

    /** The recording from its first byte, then the connection stays open until the client closes it. */
    static void play(Socket connection, byte[] stream, List<Step> steps) {
        String peer = connection.getRemoteSocketAddress().toString();
        System.out.println("Verbindung von " + peer);
        try (connection) {
            OutputStream output = connection.getOutputStream();
            long started = System.nanoTime();
            long sent = 0;
            for (Step step : steps) {
                long due = started + step.at().toNanos();
                long wait = due - System.nanoTime();
                if (wait > 0) Thread.sleep(Duration.ofNanos(wait));
                output.write(stream, (int) sent, (int) (step.end() - sent));
                output.flush();
                sent = step.end();
            }
            System.out.printf("%s: Ende der Aufzeichnung nach %d Bytes, Verbindung bleibt offen%n", peer, sent);
            InputStream input = connection.getInputStream();
            while (input.read() >= 0) {
                // The client sends nothing; reading only notices when it closes.
            }
            System.out.println(peer + ": vom Client geschlossen");
        } catch (IOException ex) {
            System.out.println(peer + ": Verbindung beendet (" + ex.getMessage() + ")");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    /** The recorded spacing: each line of the {@code .times} file says how many bytes had arrived when. */
    static List<Step> steps(Path timesFile, long length, double speed) throws IOException {
        List<Step> steps = new ArrayList<>();
        Instant first = null;
        long previous = 0;
        for (String line : Files.readAllLines(timesFile, StandardCharsets.US_ASCII)) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] fields = line.trim().split(" ");
            if (fields.length != 2) throw new IOException("Ungültige Zeile in " + timesFile + ": " + line);
            long end = Long.parseLong(fields[0]);
            Instant received = Instant.parse(fields[1]);
            if (first == null) first = received;
            if (end <= previous || end > length) {
                throw new IOException("Bytezahl passt nicht zur Aufzeichnung in " + timesFile + ": " + line);
            }
            long nanos = (long) (Duration.between(first, received).toNanos() / speed);
            steps.add(new Step(end, Duration.ofNanos(Math.max(0, nanos))));
            previous = end;
        }
        if (previous < length) {
            Duration last = steps.isEmpty() ? Duration.ZERO : steps.getLast().at();
            steps.add(new Step(length, last));
        }
        return steps;
    }

    /** Steady spacing at {@code bytesPerSecond}; 0 sends everything at once. */
    static List<Step> steady(long length, int bytesPerSecond) {
        List<Step> steps = new ArrayList<>();
        if (bytesPerSecond == 0) {
            if (length > 0) steps.add(new Step(length, Duration.ZERO));
            return steps;
        }
        for (long start = 0; start < length; start += CHUNK) {
            long end = Math.min(start + CHUNK, length);
            steps.add(new Step(end, Duration.ofNanos(start * 1_000_000_000L / bytesPerSecond)));
        }
        return steps;
    }

    static Path timesBeside(Path recording) {
        String name = recording.getFileName().toString();
        String base = name.endsWith(".bin") ? name.substring(0, name.length() - 4) : name;
        return recording.resolveSibling(base + ".times");
    }

    private static String value(String[] args, int index) {
        if (index >= args.length) usage("Wert fehlt nach " + args[index - 1]);
        return args[index];
    }

    private static void usage(String why) {
        System.err.println(why);
        System.err.println("Aufruf: java devtools/WinLaufenReplay.java AUFZEICHNUNG.bin [--port 4444] "
                + "[--bind 127.0.0.1] [--speed 1] [--rate 2048] [--once]");
        System.exit(2);
    }
}
