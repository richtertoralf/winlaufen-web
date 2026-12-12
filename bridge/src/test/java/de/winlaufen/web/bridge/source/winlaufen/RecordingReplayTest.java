package de.winlaufen.web.bridge.source.winlaufen;

import de.winlaufen.web.bridge.state.CanonicalStateStore;
import de.winlaufen.web.contract.Competition;
import de.winlaufen.web.contract.PresentationConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.ObjectInputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * #26: a connection recorded by the bridge holds exactly the bytes WinLaufen sent, and the replay
 * program in {@code devtools/} plays it so that a bridge reads the same stream again. Real sockets
 * on ports the operating system hands out, never TCP 4444.
 */
class RecordingReplayTest {

    private static final String FIXTURE = "/protocol/dsv-groups/server-stream.bin";
    private static final Path REPLAY = Path.of("").toAbsolutePath().getParent()
            .resolve("devtools").resolve("WinLaufenReplay.java");

    @TempDir
    Path temp;

    @Test @Timeout(30)
    void aRecordedConnectionHoldsExactlyWhatWinLaufenSent() throws Exception {
        byte[] sent = fixture();
        CountDownLatch done = new CountDownLatch(1);
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Thread.ofVirtual().start(() -> {
                try (Socket connection = server.accept()) {
                    OutputStream output = connection.getOutputStream();
                    // In parts, as a network delivers it.
                    for (int offset = 0; offset < sent.length; offset += 4096) {
                        output.write(sent, offset, Math.min(4096, sent.length - offset));
                        output.flush();
                    }
                    done.await(20, TimeUnit.SECONDS);
                } catch (Exception ignored) { }
            });
            Path recordings = temp.resolve("recordings");
            StreamRecorder recorder = new StreamRecorder(recordings);
            recorder.enabled(true);
            CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
            try (WinLaufenClient client = new WinLaufenClient("localhost", server.getLocalPort(), store, recorder)) {
                client.start();
                List<String> expected = tables(sent);
                // The recording reads ahead of the deserializer, so the tables decide when all is in.
                await(() -> expected.equals(tables(store)));
                assertEquals(".bin, gelesen bis Byte " + sent.length, suffix(recorder.position()));
                assertNotNull(client.diagnostics().recording());
                assertEquals(recordings.toString(), client.diagnostics().recordingDirectory());
            } finally {
                done.countDown();
            }
            assertNull(recorder.current(), "the recording ends with its connection");
            Path recorded = only(recordings, ".bin");
            assertArrayEquals(sent, Files.readAllBytes(recorded));
            List<String> times = Files.readAllLines(only(recordings, ".times"));
            assertEquals(sent.length + "", times.getLast().split(" ")[0]);
            // One line per read from the network, not per read of the deserializer (a few bytes each).
            assertTrue(times.size() < 200, "lines in .times: " + times.size());
        }
    }

    @Test @Timeout(60)
    void theReplayProgramPlaysARecordingSoTheBridgeReadsTheSameStreamAgain() throws Exception {
        byte[] original = fixture();
        Path recording = temp.resolve("connection.bin");
        Files.write(recording, original);
        Process replay = replay(recording, "--rate", "0", "--once");
        try {
            int port = port(replay);
            Path again = temp.resolve("again");
            StreamRecorder recorder = new StreamRecorder(again);
            recorder.enabled(true);
            CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
            try (WinLaufenClient client = new WinLaufenClient("localhost", port, store, recorder)) {
                client.start();
                List<String> expected = tables(original);
                await(() -> expected.equals(tables(store)));
            }
            assertArrayEquals(original, Files.readAllBytes(only(again, ".bin")), "the same bytes again");
        } finally {
            replay.destroy();
        }
    }

    @Test @Timeout(60)
    void theReplayKeepsTheRecordedSpacing() throws Exception {
        Path recording = temp.resolve("spaced.bin");
        Files.write(recording, new byte[] {10, 20, 30});
        Instant first = Instant.parse("2026-12-12T09:00:00Z");
        Files.writeString(temp.resolve("spaced.times"), StreamRecorder.TIMES_HEADER
                + "1 " + first + "\n"
                + "2 " + first.plusMillis(400) + "\n"
                + "3 " + first.plusMillis(800) + "\n", StandardCharsets.US_ASCII);
        Process replay = replay(recording, "--once");
        try (Socket connection = new Socket(InetAddress.getLoopbackAddress(), port(replay))) {
            InputStream input = connection.getInputStream();
            assertEquals(10, input.read());
            long start = System.nanoTime();
            assertEquals(20, input.read());
            long second = System.nanoTime() - start;
            assertEquals(30, input.read());
            long third = System.nanoTime() - start;
            assertTrue(second >= TimeUnit.MILLISECONDS.toNanos(300), "second part after about 400 ms: " + second);
            assertTrue(third >= TimeUnit.MILLISECONDS.toNanos(700), "third part after about 800 ms: " + third);
        } finally {
            replay.destroy();
        }
    }

    private static Process replay(Path recording, String... options) throws Exception {
        assertTrue(Files.isRegularFile(REPLAY), REPLAY.toString());
        String java = ProcessHandle.current().info().command().orElse("java");
        List<String> command = new java.util.ArrayList<>(List.of(java, REPLAY.toString(), recording.toString(),
                "--port", "0"));
        command.addAll(List.of(options));
        return new ProcessBuilder(command).redirectErrorStream(true).start();
    }

    /** The port from the program's line „Wartet auf ADDRESS:PORT“. */
    private static int port(Process replay) throws Exception {
        BufferedReader output = new BufferedReader(new InputStreamReader(replay.getInputStream(), StandardCharsets.UTF_8));
        Pattern waiting = Pattern.compile("Wartet auf .*:(\\d+)");
        StringBuilder seen = new StringBuilder();
        for (String line = output.readLine(); line != null; line = output.readLine()) {
            seen.append(line).append('\n');
            Matcher matcher = waiting.matcher(line);
            if (matcher.find()) {
                Thread.ofVirtual().start(() -> output.lines().forEach(ignored -> { }));
                return Integer.parseInt(matcher.group(1));
            }
        }
        throw new AssertionError("Replay did not start:\n" + seen);
    }

    /** Every table with its class, round and rows; the revision counts more than results and stays out. */
    private static List<String> tables(Competition competition) {
        return competition.classes().stream()
                .flatMap(type -> type.rounds().stream().map(round -> type.index() + " " + type.name() + " "
                        + round.roundOrHeat() + " " + round.headers() + " " + round.rows()))
                .toList();
    }

    private static List<String> tables(byte[] stream) throws Exception {
        return tables(competition(stream));
    }

    private static List<String> tables(CanonicalStateStore store) {
        Competition competition = store.get().state().competition();
        return competition == null ? List.of() : tables(competition);
    }

    /** The competition a bridge builds from the stream read directly, without a socket. */
    private static Competition competition(byte[] stream) throws Exception {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        try (ObjectInputStream input = new ObjectInputStream(new ByteArrayInputStream(stream))) {
            WinLaufenProtocolReader reader = new WinLaufenProtocolReader(input, clock -> { }, store::result);
            while (true) {
                try { reader.readNext(); } catch (EOFException end) { break; }
            }
        }
        return store.get().state().competition();
    }

    private static byte[] fixture() throws Exception {
        try (InputStream input = RecordingReplayTest.class.getResourceAsStream(FIXTURE)) {
            return input.readAllBytes();
        }
    }

    private static String suffix(String position) {
        return position == null ? null : position.substring(position.indexOf(".bin"));
    }

    private static Path only(Path directory, String suffix) throws Exception {
        try (Stream<Path> files = Files.list(directory)) {
            List<Path> found = files.filter(file -> file.toString().endsWith(suffix)).toList();
            assertEquals(1, found.size(), found.toString());
            return found.getFirst();
        }
    }

    private static void await(BooleanSupplier condition) throws Exception {
        long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > limit) throw new AssertionError("Timed out");
            Thread.sleep(20);
        }
    }
}
