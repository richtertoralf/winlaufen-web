package de.winlaufen.web.liveserver.web;

import de.winlaufen.web.contract.ContractJson;
import de.winlaufen.web.contract.SourceHealth;
import de.winlaufen.web.liveserver.state.PublishedStartListStore;
import de.winlaufen.web.liveserver.state.PublishedStateStore;
import de.winlaufen.web.liveserver.state.PublishedStateStoreTest;
import java.net.ServerSocket;
import java.net.URI;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * #15: one writer per instance. While a bridge connection is open, a second one is refused, and
 * neither the refusal nor the refused connection's close touches the published state.
 */
class SingleWriterTest {

    private static final String SECRET = "single-writer-test-secret";

    private PublishedStateStore store;
    private LiveWebSocketServer server;

    @BeforeEach
    void start() throws Exception {
        store = new PublishedStateStore("local");
        int port;
        try (ServerSocket probe = new ServerSocket(0)) {
            port = probe.getLocalPort();
        }
        server = new LiveWebSocketServer("127.0.0.1", port, store,
                new PublishedStartListStore("local"), "local", SECRET);
        server.start();
        server.awaitStart();
    }

    @AfterEach
    void stop() throws Exception {
        server.stop(1_000);
    }

    @Test
    void aSecondBridgeIsRefusedWhileTheFirstWrites() throws Exception {
        Bridge first = connect();
        first.send(ContractJson.snapshot(PublishedStateStoreTest.snapshot("stream-a", 1, "10:00:01")));
        assertTrue(first.next().contains("\"type\":\"ack\""));

        // The server closes the refused connection as soon as it opens, so whether the handshake
        // still counts as open when connectBlocking returns is a race; only the close code counts.
        Bridge second = bridge();
        second.connectBlocking(3, TimeUnit.SECONDS);
        assertEquals(LiveWebSocketServer.CLOSE_WRITER_ACTIVE,
                second.closeCode.get(3, TimeUnit.SECONDS));

        // The refused connection's close neither detaches nor degrades the writer's state.
        assertTrue(store.get().bridgeLinkConnected());
        assertEquals(SourceHealth.CONNECTED, store.get().state().sourceHealth());
        first.send(ContractJson.snapshot(PublishedStateStoreTest.snapshot("stream-a", 2, "10:00:02")));
        assertTrue(first.next().contains("\"type\":\"ack\""));
        assertEquals("10:00:02", store.get().state().clock());
    }

    @Test
    void theNextBridgeIsAcceptedOnceTheWriterHasGone() throws Exception {
        Bridge first = connect();
        first.send(ContractJson.snapshot(PublishedStateStoreTest.snapshot("stream-a", 1, "10:00:01")));
        first.next();
        first.closeBlocking();
        awaitDetached();
        assertEquals(SourceHealth.DISCONNECTED, store.get().state().sourceHealth());

        Bridge next = connect();
        next.send(ContractJson.snapshot(PublishedStateStoreTest.snapshot("stream-b", 1, "10:05:00")));
        assertTrue(next.next().contains("\"type\":\"ack\""));
        assertEquals("10:05:00", store.get().state().clock());
        assertTrue(store.get().bridgeLinkConnected());
    }

    private void awaitDetached() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (store.get().bridgeLinkConnected() && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertFalse(store.get().bridgeLinkConnected());
    }

    private Bridge connect() throws Exception {
        Bridge bridge = bridge();
        assertTrue(bridge.connectBlocking(3, TimeUnit.SECONDS));
        return bridge;
    }

    private Bridge bridge() throws Exception {
        return new Bridge(new URI("ws://127.0.0.1:" + server.getPort()
                + LiveWebSocketServer.ingestPath("local")),
                Map.of("Authorization", "Bearer " + SECRET));
    }

    private static final class Bridge extends WebSocketClient {
        final CompletableFuture<Integer> closeCode = new CompletableFuture<>();
        final BlockingQueue<String> messages = new LinkedBlockingQueue<>();

        Bridge(URI uri, Map<String, String> headers) {
            super(uri, headers);
        }

        @Override public void onOpen(ServerHandshake handshake) { }
        @Override public void onMessage(String message) { messages.add(message); }
        @Override public void onClose(int code, String reason, boolean remote) {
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
