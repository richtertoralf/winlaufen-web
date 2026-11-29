package de.winlaufen.web.bridge.output;

import de.winlaufen.web.bridge.config.OutputTargetConfig;
import de.winlaufen.web.bridge.config.OutputTargetType;
import de.winlaufen.web.bridge.state.CanonicalStateStore;
import de.winlaufen.web.contract.BridgeKey;
import de.winlaufen.web.contract.PresentationConfig;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.ByteBuffer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #14: a live server that waits for the operator's approval is shown as such, not as a failure. */
class OutputApprovalStateTest {

    @Test
    void aPendingApprovalIsReportedWithTheIdToApproveAndKeptBetweenAttempts() throws Exception {
        int port;
        try (ServerSocket probe = new ServerSocket(0)) {
            port = probe.getLocalPort();
        }
        AtomicReference<String> name = new AtomicReference<>();
        CountDownLatch attempted = new CountDownLatch(2);
        WebSocketServer liveServer = new WebSocketServer(new InetSocketAddress("127.0.0.1", port)) {
            @Override public void onOpen(WebSocket connection, ClientHandshake handshake) {
                name.set(handshake.getFieldValue(WebSocketOutputAdapter.BRIDGE_NAME_HEADER));
                attempted.countDown();
                connection.close(WebSocketOutputAdapter.CLOSE_APPROVAL_PENDING, "Freigabe ausstehend");
            }
            @Override public void onClose(WebSocket connection, int code, String reason, boolean remote) { }
            @Override public void onMessage(WebSocket connection, String message) { }
            @Override public void onMessage(WebSocket connection, ByteBuffer message) { }
            @Override public void onError(WebSocket connection, Exception ex) { }
            @Override public void onStart() { }
        };
        liveServer.setReuseAddr(true);
        liveServer.start();
        String key = BridgeKey.generate();
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        WebSocketOutputAdapter adapter = new WebSocketOutputAdapter(new OutputTargetConfig("presentation",
                OutputTargetType.SELFHOST, true, URI.create("ws://127.0.0.1:" + port + "/bridge/v1/channels/local"),
                "local", key), "stream", store.get());
        try {
            adapter.start();
            assertTrue(attempted.await(10, TimeUnit.SECONDS), "the bridge keeps asking");
            OutputTargetRuntime runtime = adapter.runtime();
            assertEquals(OutputConnectionState.AWAITING_APPROVAL, runtime.state(),
                    "between attempts the target still says it waits for approval");
            assertTrue(runtime.lastError().contains("winlaufen-web --approve " + BridgeKey.id(key)),
                    runtime.lastError());
            assertTrue(name.get() != null, "the bridge names itself for the operator");
        } finally {
            adapter.close();
            liveServer.stop(1_000);
        }
    }
}
