package de.winlaufen.web.bridge.source.winlaufen;

import de.winlaufen.web.bridge.state.CanonicalStateStore;
import de.winlaufen.web.contract.PresentationConfig;
import de.winlaufen.web.contract.SourceHealth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.ObjectOutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Protocol integration against a real socket.
 *
 * <p>The listener runs on a port the operating system hands out, never on TCP 4444. On a real
 * Sprecher-PC that port belongs to WinLaufen, and a build there must not fail because the machine
 * is doing its job. The production default is unchanged and lives in the client.
 */
class WinLaufenClientTest {

    /** #13: after „Verbinden“ in WinLaufen the bridge follows within a few seconds, not ten. */
    @Test
    void theSourceIsRetriedWithinThreeSeconds() {
        assertEquals(0, WinLaufenClient.retryDelayMillis(0));
        assertEquals(2_000, WinLaufenClient.retryDelayMillis(1));
        assertEquals(3_000, WinLaufenClient.retryDelayMillis(2));
        assertEquals(3_000, WinLaufenClient.retryDelayMillis(50));
    }

    @Test
    void anEmptySourceNeverConnectsAndCanBeConfiguredLater() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            server.setSoTimeout(300);
            CanonicalStateStore state = new CanonicalStateStore(PresentationConfig.defaults(), null);
            try (WinLaufenClient client = new WinLaufenClient("", server.getLocalPort(), state)) {
                client.start();
                org.junit.jupiter.api.Assertions.assertThrows(java.net.SocketTimeoutException.class,
                        server::accept);
                assertEquals(SourceHealth.DISCONNECTED, state.get().state().sourceHealth());
                assertNull(state.get().state().clock());
                client.reconnectTo("localhost");
                server.setSoTimeout(2_000);
                try (var connection = server.accept()) {
                    assertTrue(connection.isConnected());
                }
            }
        }
    }

    @Test
    void disablingTheSourceRejectsAPreviouslySelectedHost() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            server.setSoTimeout(300);
            CanonicalStateStore state = new CanonicalStateStore(PresentationConfig.defaults(), null);
            try (WinLaufenClient client = new WinLaufenClient("localhost", server.getLocalPort(), state)) {
                // Reproduce the worker selecting a host just before the operator disables it.
                client.reconnectTo("");
                var consume = WinLaufenClient.class.getDeclaredMethod("consumeConnection", String.class);
                consume.setAccessible(true);
                consume.invoke(client, "localhost");
                assertThrows(java.net.SocketTimeoutException.class, server::accept);
                assertEquals(SourceHealth.DISCONNECTED, state.get().state().sourceHealth());
            }
        }
    }

    @Test @Timeout(10)
    void protocolDiagnosisIsStableWithinConnectionAndResetsOnReconnect() throws Exception {
        for (boolean legacyFirst : List.of(false, true)) {
            try (var server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
                server.setSoTimeout(2_000);
                var store = new CanonicalStateStore(PresentationConfig.defaults(), null);
                try (var client = new WinLaufenClient("localhost", server.getLocalPort(), store)) {
                    assertEquals(ProtocolVariant.UNKNOWN, client.protocolVariant());
                    client.start();
                    try (var socket = server.accept();
                         var output = new ObjectOutputStream(socket.getOutputStream())) {
                        assertEquals(ProtocolVariant.UNKNOWN, client.protocolVariant());
                        var expected = legacyFirst ? ProtocolVariant.LEGACY : ProtocolVariant.CURRENT;
                        for (int i = 0; i < 4; i++) {
                            String clock = "10:00:0" + i;
                            boolean legacy = i < 2 ? legacyFirst : !legacyFirst;
                            output.writeObject(legacy ? new java.util.Vector<>(List.of(clock)) : "Uhr" + clock);
                            // Message acts as a barrier after the diagnosis callback.
                            output.writeObject(new java.util.Vector<>(List.of("barrier" + i, "nachricht")));
                            output.flush();
                            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
                            while (!("barrier" + i).equals(store.get().state().message())
                                    && System.nanoTime() < deadline) Thread.sleep(5);
                            assertEquals("barrier" + i, store.get().state().message());
                            assertEquals(clock, store.get().state().clock());
                            assertEquals(expected, client.protocolVariant());
                        }
                    }
                    try (var socket = server.accept();
                         var output = new ObjectOutputStream(socket.getOutputStream())) {
                        assertEquals(ProtocolVariant.UNKNOWN, client.protocolVariant());
                        output.writeObject(new java.util.Vector<>(List.of("fresh", "nachricht")));
                        output.flush();
                        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
                        while (!"fresh".equals(store.get().state().message())
                                && System.nanoTime() < deadline) Thread.sleep(5);
                        assertEquals("fresh", store.get().state().message());
                        assertEquals(ProtocolVariant.UNKNOWN, client.protocolVariant());
                    }
                }
            }
        }
    }

    @Test @Timeout(10)
    void legacyResultsAndUnknownVectorsKeepConnectionButEofReconnects() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            server.setSoTimeout(2_000);
            var store = new CanonicalStateStore(PresentationConfig.defaults(), null);
            var updates = new java.util.concurrent.LinkedBlockingQueue<
                    de.winlaufen.web.bridge.state.CanonicalSnapshot>();
            store.addListener(updates::add);
            try (var client = new WinLaufenClient("localhost", server.getLocalPort(), store)) {
                client.start();
                try (var connection = server.accept();
                     var output = new ObjectOutputStream(connection.getOutputStream())) {
                    output.writeObject(new java.util.Vector<>(List.of("10:29:27")));
                    output.flush();
                    // #115: the stream header alone already publishes the connection.
                    assertEquals("10:29:27", next(updates, u -> u.state().clock() != null).state().clock());
                    output.writeObject(LegacyProtocolFixture.result());
                    output.flush();
                    // The separate terminator may arrive after the client's 500ms read timeout.
                    Thread.sleep(700);
                    assertNull(store.get().state().competition());
                    output.writeObject("ende");
                    output.flush();
                    var result = updates.poll(2, TimeUnit.SECONDS);
                    assertNotNull(result);
                    assertEquals(List.of(LegacyProtocolFixture.ROW),
                            result.state().competition().classes().get(10).snapshot().rows());
                    output.writeObject(new java.util.Vector<>(List.of("unbekannt", 123)));
                    output.writeObject(new java.util.Vector<>(List.of("10:29:28")));
                    output.writeObject(new java.util.Vector<>(List.of("10:29:29")));
                    output.flush();
                    for (String time : List.of("10:29:28", "10:29:29")) {
                        var update = updates.poll(2, TimeUnit.SECONDS);
                        assertNotNull(update);
                        assertEquals(time, update.state().clock());
                        assertEquals(SourceHealth.CONNECTED, update.state().sourceHealth());
                        assertEquals(result.state().competition(), update.state().competition());
                    }
                    connection.setSoTimeout(200);
                    assertThrows(SocketTimeoutException.class, () -> connection.getInputStream().read());
                    server.setSoTimeout(200);
                    assertThrows(SocketTimeoutException.class, server::accept);
                }
                // Server closes the established socket: this real EOF must still reconnect.
                server.setSoTimeout(2_000);
                try (var next = server.accept();
                     var output = new ObjectOutputStream(next.getOutputStream())) {
                    var disconnected = updates.poll(2, TimeUnit.SECONDS);
                    assertNotNull(disconnected);
                    assertEquals(SourceHealth.DISCONNECTED, disconnected.state().sourceHealth());
                    assertNull(next(updates, u -> u.state().clock() == null).state().clockSample(),
                            "without a connection there is no current competition time (#115)");
                    output.writeObject(new java.util.Vector<>(List.of("10:29:30")));
                    output.flush();
                    var recovered = next(updates, u -> "10:29:30".equals(u.state().clock()));
                    assertNotNull(recovered);
                    assertEquals("10:29:30", recovered.state().clock());
                    assertEquals(SourceHealth.CONNECTED, recovered.state().sourceHealth());
                }
            }
        }
    }

    @Test @Timeout(15)
    void legacyClocksKeepOneConnectionAliveBeyondInitialHeartbeatDeadline() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            server.setSoTimeout(2_000);
            CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
            var updates = new java.util.concurrent.LinkedBlockingQueue<String>();
            List<SourceHealth> health = new CopyOnWriteArrayList<>();
            store.addListener(event -> {
                health.add(event.state().sourceHealth());
                if (event.state().clock() != null) updates.add(event.state().clock());
            });
            try (WinLaufenClient client = new WinLaufenClient("localhost", server.getLocalPort(), store)) {
                client.start();
                try (var connection = server.accept();
                     var output = new ObjectOutputStream(connection.getOutputStream())) {
                    for (String time : List.of("09:33:50", "09:33:51", "09:33:52", "09:33:53")) {
                        var vector = new java.util.Vector<String>(10);
                        vector.add(time);
                        output.writeObject(vector);
                        output.flush();
                        assertEquals(time, updates.poll(2, TimeUnit.SECONDS));
                        assertEquals(time, store.get().state().clock());
                        assertEquals(SourceHealth.CONNECTED, store.get().state().sourceHealth());
                        Thread.sleep(1_100);
                    }
                    // More than four seconds since connection establishment: still one connection.
                    assertTrue(health.stream().allMatch(SourceHealth.CONNECTED::equals), health.toString());
                    connection.setSoTimeout(200);
                    assertThrows(SocketTimeoutException.class, () -> connection.getInputStream().read(),
                            "Connection must remain open and read-only");
                    server.setSoTimeout(200);
                    assertThrows(SocketTimeoutException.class, server::accept, "No reconnect");
                }
            }
        }
    }

    /**
     * #115: a stream with result blocks and no clock at all, as observed once with „Uhrzeit vom
     * Zeitmessgerät einblenden“ and no timing device. The connection counts as connected from the
     * stream header on, also before the first result and through a pause longer than the clock
     * timeout; results arrive, no competition time is made up, and the client sends nothing.
     */
    /**
     * #249: after a failed attempt, a connection whose stream header arrives is connected, and the
     * operator no longer reads the earlier reason, even before WinLaufen sends any data.
     */
    @Test @Timeout(20)
    void aConnectionWithoutDataClearsTheReasonOfAnEarlierFailedAttempt() throws Exception {
        int port;
        try (ServerSocket probe = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            port = probe.getLocalPort();
        }
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        try (WinLaufenClient client = new WinLaufenClient("127.0.0.1", port, store)) {
            client.start();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (client.diagnostics().reason() == null && System.nanoTime() < deadline) Thread.sleep(10);
            assertNotNull(client.diagnostics().reason(), "the refused attempt has a reason");
            try (ServerSocket server = new ServerSocket(port, 1, InetAddress.getLoopbackAddress())) {
                server.setSoTimeout(10_000);
                try (var connection = server.accept()) {
                    var output = new ObjectOutputStream(connection.getOutputStream());
                    output.flush();
                    awaitHealth(store, SourceHealth.CONNECTED);
                    assertNull(client.diagnostics().reason(), "no stale reason while connected");
                    assertNull(client.diagnostics().lastDataAt(), "still no data from WinLaufen");
                }
            }
        }
    }

    /**
     * A source that accepts the connection but writes the stream header only later keeps the one
     * connection. Observed with WinSpringen: after giving up such a connection within 0.5 s the bridge
     * left it behind as a receiver, and the source then skipped packets of other receivers.
     */
    @Test @Timeout(20)
    void aLateStreamHeaderKeepsTheFirstConnection() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            server.setSoTimeout(5_000);
            CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
            try (WinLaufenClient client = new WinLaufenClient("localhost", server.getLocalPort(), store);
                 var connection = acceptAfterStart(client, server)) {
                Thread.sleep(2_000);
                var output = new ObjectOutputStream(connection.getOutputStream());
                writeBlock(output);
                awaitHealth(store, SourceHealth.CONNECTED);
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
                while (store.get().state().competition() == null && System.nanoTime() < deadline) Thread.sleep(10);
                assertEquals(1, store.get().state().competition().classes().size(), "the first result arrives");
                server.setSoTimeout(200);
                assertThrows(SocketTimeoutException.class, server::accept, "no second connection");
            }
        }
    }

    @Test @Timeout(20)
    void withoutAnyClockTheConnectionIsConnectedThroughAPauseAndResultsArrive() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            server.setSoTimeout(5_000);
            CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
            List<SourceHealth> health = new CopyOnWriteArrayList<>();
            store.addListener(event -> health.add(event.state().sourceHealth()));
            try (WinLaufenClient client = new WinLaufenClient("localhost", server.getLocalPort(), store);
                 var connection = acceptAfterStart(client, server)) {
                var output = new ObjectOutputStream(connection.getOutputStream());
                output.flush();
                awaitHealth(store, SourceHealth.CONNECTED);
                assertNull(store.get().state().clock(), "connected before the first result, without a clock");

                Thread.sleep(Heartbeat.CLOCK_TIMEOUT_NANOS / 1_000_000 + 1_500);
                writeBlock(output);
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
                while (store.get().state().competition() == null && System.nanoTime() < deadline) Thread.sleep(10);
                assertEquals(1, store.get().state().competition().classes().size(), "the result arrives");

                Thread.sleep(Heartbeat.CLOCK_TIMEOUT_NANOS / 1_000_000 + 1_500);
                assertEquals(SourceHealth.CONNECTED, store.get().state().sourceHealth(),
                        "a pause without clock and without results is no connection failure");
                assertNull(store.get().state().clock(), "no competition time is made up");
                assertTrue(health.stream().allMatch(SourceHealth.CONNECTED::equals), health.toString());
                connection.setSoTimeout(200);
                assertThrows(SocketTimeoutException.class, () -> connection.getInputStream().read(),
                        "Connection must remain open and read-only");
                server.setSoTimeout(200);
                assertThrows(SocketTimeoutException.class, server::accept, "No reconnect");
            }
        }
    }

    /**
     * #115: a clock that starts and stops on an existing connection only changes the competition
     * time. After the clock timeout it is unavailable, together with its measurement; the
     * connection stays, and the next telegram brings the time back.
     */
    @Test @Timeout(20)
    void aClockThatStopsMakesTheTimeUnavailableWithoutReconnecting() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            server.setSoTimeout(5_000);
            CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
            List<SourceHealth> health = new CopyOnWriteArrayList<>();
            store.addListener(event -> health.add(event.state().sourceHealth()));
            try (WinLaufenClient client = new WinLaufenClient("localhost", server.getLocalPort(), store);
                 var connection = acceptAfterStart(client, server)) {
                var output = new ObjectOutputStream(connection.getOutputStream());
                output.writeObject("Uhr12:00:00");
                output.flush();
                awaitClock(store, "12:00:00");
                assertNotNull(store.get().state().clockSample());

                Thread.sleep(Heartbeat.CLOCK_TIMEOUT_NANOS / 1_000_000 + 1_500);
                assertNull(store.get().state().clock(), "the competition time is unavailable");
                assertNull(store.get().state().clockSample(), "and so is its measurement");
                assertEquals(SourceHealth.CONNECTED, store.get().state().sourceHealth());

                output.writeObject("Uhr12:00:06");
                output.flush();
                awaitClock(store, "12:00:06");
                assertTrue(health.stream().allMatch(SourceHealth.CONNECTED::equals), health.toString());
                server.setSoTimeout(200);
                assertThrows(SocketTimeoutException.class, server::accept, "No reconnect");
            }
        }
    }

    private static de.winlaufen.web.bridge.state.CanonicalSnapshot next(
            java.util.concurrent.BlockingQueue<de.winlaufen.web.bridge.state.CanonicalSnapshot> updates,
            java.util.function.Predicate<de.winlaufen.web.bridge.state.CanonicalSnapshot> wanted)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < deadline) {
            var update = updates.poll(100, TimeUnit.MILLISECONDS);
            if (update != null && wanted.test(update)) return update;
        }
        fail("no matching update");
        return null;
    }

    private static void awaitHealth(CanonicalStateStore store, SourceHealth expected) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (store.get().state().sourceHealth() != expected && System.nanoTime() < deadline) Thread.sleep(10);
        assertEquals(expected, store.get().state().sourceHealth());
    }

    private static void awaitClock(CanonicalStateStore store, String expected) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (!expected.equals(store.get().state().clock()) && System.nanoTime() < deadline) Thread.sleep(10);
        assertEquals(expected, store.get().state().clock());
    }

    /**
     * #115: the original stream without any clock (WinLaufen 21.0, `biathlon-no-clock`) through
     * the client: connected throughout, every result and both finish hints of the bundled block,
     * still connected after a pause longer than the clock timeout.
     */
    @Test @Timeout(20)
    void theOriginalStreamWithoutClockStaysConnectedAndDeliversEveryResult() throws Exception {
        byte[] stream;
        try (var input = WinLaufenClientTest.class.getResourceAsStream("/protocol/biathlon-no-clock/connection-1.bin")) {
            stream = input.readAllBytes();
        }
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            server.setSoTimeout(5_000);
            CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
            try (WinLaufenClient client = new WinLaufenClient("localhost", server.getLocalPort(), store);
                 var connection = acceptAfterStart(client, server)) {
                connection.getOutputStream().write(stream);
                connection.getOutputStream().flush();
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                while (finishHints(store) < 14 && System.nanoTime() < deadline) Thread.sleep(10);
                assertEquals(14, finishHints(store), "13 blocks, one of them with two timings");

                Thread.sleep(Heartbeat.CLOCK_TIMEOUT_NANOS / 1_000_000 + 1_500);
                assertEquals(SourceHealth.CONNECTED, store.get().state().sourceHealth());
                assertNull(store.get().state().clock());
                server.setSoTimeout(200);
                assertThrows(SocketTimeoutException.class, server::accept, "No reconnect");
            }
        }
    }

    private static int finishHints(CanonicalStateStore store) {
        var history = store.get().state().finishHistory();
        return history == null ? 0 : history.hints().size();
    }

    @Test
    void keepAliveIsSetSoThatAMissingPeerIsNoticedWithoutAClock() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
             var socket = new java.net.Socket(InetAddress.getLoopbackAddress(), server.getLocalPort())) {
            WinLaufenClient.keepAlive(socket);
            assertTrue(socket.getKeepAlive());
            if (socket.supportedOptions().contains(jdk.net.ExtendedSocketOptions.TCP_KEEPIDLE)) {
                assertEquals(5, socket.getOption(jdk.net.ExtendedSocketOptions.TCP_KEEPIDLE));
                assertEquals(3, socket.getOption(jdk.net.ExtendedSocketOptions.TCP_KEEPINTERVAL));
                assertEquals(3, socket.getOption(jdk.net.ExtendedSocketOptions.TCP_KEEPCOUNT));
            }
        }
    }

    private static java.net.Socket acceptAfterStart(WinLaufenClient client, ServerSocket server) throws Exception {
        client.start();
        return server.accept();
    }

    private static void writeBlock(ObjectOutputStream out) throws Exception {
        out.writeObject("Standardwettkampf"); out.writeObject(1); out.writeObject(1);
        out.writeObject(new String[]{"Herren"}); out.writeObject(new int[]{0});
        out.writeObject(0); out.writeObject(0); out.writeObject(0); out.writeObject(0);
        out.writeObject(new Object[]{"1", "7", "Muster, Max", "0:12:34.5"});
        out.writeObject("tabelle");
        out.writeObject(new String[]{"Rang", "StNr", "Name, Vorname", "Laufzeit"});
        out.writeObject("ende");
        out.flush();
    }
}
