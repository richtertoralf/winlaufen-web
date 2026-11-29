package de.winlaufen.web.liveserver.web;

import de.winlaufen.web.contract.BridgeApprovals;
import de.winlaufen.web.contract.BridgeKey;
import de.winlaufen.web.contract.ContractJson;
import de.winlaufen.web.contract.ContractLimits;
import de.winlaufen.web.liveserver.config.LiveServerConfig;
import de.winlaufen.web.liveserver.state.PublishedStartListStore;
import de.winlaufen.web.liveserver.state.PublishedStateStore;
import de.winlaufen.web.liveserver.state.PublishedStateStoreTest;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.ServerSocket;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #14/#34: a bridge writes only after its key was approved once at the live server. */
class BridgeApprovalTest {

    @TempDir Path dir;
    private Path approvals;
    private Path pending;
    private PublishedStateStore store;
    private LiveWebSocketServer server;

    @BeforeEach
    void start() throws Exception {
        approvals = dir.resolve("live-server-bridges");
        pending = dir.resolve("live-server-pending");
        store = new PublishedStateStore("local");
        int port;
        try (ServerSocket probe = new ServerSocket(0)) {
            port = probe.getLocalPort();
        }
        server = new LiveWebSocketServer("127.0.0.1", port, store, new PublishedStartListStore("local"), "local",
                new BridgeAuthorization(approvals, pending, null, Clock.systemUTC()),
                ContractLimits.MAX_INGEST_MESSAGE_BYTES, ContractLimits.MAX_BROWSER_MESSAGE_BYTES, 100);
        server.start();
        server.awaitStart();
    }

    @AfterEach
    void stop() throws Exception {
        server.shutdown();
    }

    @Test
    void anUnknownKeyWaitsForApprovalAndIsListedWithItsShortId() throws Exception {
        String key = BridgeKey.generate();
        Bridge bridge = connect(key, "Zeitnahme-PC");

        assertEquals(LiveWebSocketServer.CLOSE_APPROVAL_PENDING, bridge.closeCode.get(3, TimeUnit.SECONDS));
        var waiting = BridgeAuthorization.readPending(pending);
        assertEquals(1, waiting.size());
        assertEquals(BridgeKey.id(key), waiting.get(0).id());
        assertEquals("Zeitnahme-PC", waiting.get(0).name());
        assertFalse(Files.readString(pending).contains(key), "the pending list holds no usable key");
        assertFalse(store.get().bridgeLinkConnected(), "a waiting bridge is not a connected bridge");
    }

    @Test
    void anApprovedKeyWritesAndARevocationEndsTheRunningSession() throws Exception {
        String key = BridgeKey.generate();
        connect(key, "Zeitnahme-PC").closeCode.get(3, TimeUnit.SECONDS);
        assertEquals(0, approve(BridgeKey.id(key)));

        Bridge bridge = connect(key, "Zeitnahme-PC");
        assertTrue(bridge.opened.get(3, TimeUnit.SECONDS));
        bridge.send(ContractJson.snapshot(PublishedStateStoreTest.snapshot("stream", 1, "11:22:33")));
        assertTrue(bridge.next().contains("\"type\":\"ack\""));
        assertEquals("11:22:33", store.get().state().clock());

        assertEquals(0, command("--revoke", BridgeKey.id(key)));
        assertEquals(LiveWebSocketServer.CLOSE_APPROVAL_REVOKED, bridge.closeCode.get(3, TimeUnit.SECONDS));
    }

    @Test
    void theFormerDefaultKeyIsNeverAcceptedNorOfferedForApproval() throws Exception {
        Bridge bridge = connect(LiveServerConfig.DEFAULT_INGEST_SECRET, "alt");

        assertNotEquals(LiveWebSocketServer.CLOSE_APPROVAL_PENDING, bridge.closeCode.get(3, TimeUnit.SECONDS));
        assertFalse(bridge.opened.getNow(false));
        assertTrue(BridgeAuthorization.readPending(pending).isEmpty());
    }

    @Test
    void approvingAnUnknownIdChangesNothing() throws Exception {
        assertEquals(1, approve("ABCD-1234"));
        assertTrue(BridgeApprovals.read(approvals).isEmpty());
        assertEquals(2, command("--approve", "kein-id"));
    }

    @Test
    void theListShowsApprovedAndWaitingBridgesSeparately() throws Exception {
        String approved = BridgeKey.generate();
        String waiting = BridgeKey.generate();
        connect(approved, "A").closeCode.get(3, TimeUnit.SECONDS);
        connect(waiting, "B").closeCode.get(3, TimeUnit.SECONDS);
        approve(BridgeKey.id(approved));

        var out = new java.io.ByteArrayOutputStream();
        assertEquals(0, de.winlaufen.web.liveserver.BridgeApprovalCommandAccess.run(
                new String[]{"--list"}, config(), new java.io.PrintStream(out, true), System.err));
        String text = out.toString().replace("\r\n", "\n");
        assertTrue(text.contains("Freigegebene Bridges: 1\n  " + BridgeKey.id(approved) + " (A)"), text);
        assertTrue(text.contains("Wartende Bridges: 1\n  " + BridgeKey.id(waiting) + " (B)"), text);
    }

    private static void assertNotEquals(int unexpected, int actual) {
        assertFalse(unexpected == actual, "unexpected close code " + actual);
    }

    private int approve(String id) {
        return command("--approve", id);
    }

    private int command(String action, String id) {
        return de.winlaufen.web.liveserver.BridgeApprovalCommandAccess.run(new String[]{action, id}, config(),
                System.out, System.err);
    }

    private LiveServerConfig config() {
        return new LiveServerConfig("127.0.0.1", 1, "127.0.0.1", 1, "local", null, approvals, pending);
    }

    private Bridge connect(String key, String name) throws Exception {
        Map<String, String> headers = new HashMap<>();
        headers.put("Authorization", "Bearer " + key);
        headers.put(LiveWebSocketServer.BRIDGE_NAME_HEADER, name);
        Bridge bridge = new Bridge(new URI("ws://127.0.0.1:" + server.getPort() + "/bridge/v1/channels/local"),
                headers);
        bridge.connectBlocking(3, TimeUnit.SECONDS);
        return bridge;
    }

    private static final class Bridge extends WebSocketClient {
        final CompletableFuture<Boolean> opened = new CompletableFuture<>();
        final CompletableFuture<Integer> closeCode = new CompletableFuture<>();
        final BlockingQueue<String> messages = new LinkedBlockingQueue<>();

        Bridge(URI uri, Map<String, String> headers) {
            super(uri, headers);
        }

        @Override public void onOpen(ServerHandshake handshake) { opened.complete(true); }
        @Override public void onMessage(String message) { messages.add(message); }
        @Override public void onClose(int code, String reason, boolean remote) {
            opened.complete(false);
            closeCode.complete(code);
        }
        @Override public void onError(Exception ex) { }

        String next() throws InterruptedException {
            String value = messages.poll(3, TimeUnit.SECONDS);
            assertNotNull(value);
            return value;
        }
    }
}
