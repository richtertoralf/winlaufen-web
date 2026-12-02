package de.winlaufen.web.bridge.source.winlaufen;

import de.winlaufen.web.bridge.state.CanonicalStateStore;
import de.winlaufen.web.contract.PresentationConfig;
import de.winlaufen.web.contract.SourceHealth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.EOFException;
import java.io.ObjectOutputStream;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.NoRouteToHostException;
import java.net.ServerSocket;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #22: why the source is in its state, how old its data is, and what it discarded. */
class SourceDiagnosticsTest {

    @Test
    void theReasonUsesTheWordsAnOperatorActsOn() {
        assertEquals("Rechner nicht gefunden: zeitnahme", WinLaufenClient.describe(new UnknownHostException("x"), "zeitnahme"));
        assertTrue(WinLaufenClient.describe(new ConnectException("refused"), "h").startsWith("Verbindung abgelehnt"));
        assertEquals("Rechner nicht erreichbar: h", WinLaufenClient.describe(new NoRouteToHostException(), "h"));
        assertEquals("Keine Antwort von h (Zeitüberschreitung)", WinLaufenClient.describe(new SocketTimeoutException(), "h"));
        assertEquals("Verbindung zu h unterbrochen",
                WinLaufenClient.describe(new java.net.SocketException("Connection timed out"), "h"),
                "reset or no answer to TCP keepalive (#115)");
        assertEquals("WinLaufen hat die Verbindung beendet", WinLaufenClient.describe(new EOFException(), "h"));
    }

    @Test @Timeout(30)
    void aRefusedConnectionDataRejectedObjectsAndAReconnectAreReported() throws Exception {
        int closedPort;
        try (var probe = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            closedPort = probe.getLocalPort();
        }
        var store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        try (var client = new WinLaufenClient("localhost", closedPort, store)) {
            client.start();
            await(() -> client.diagnostics().reason() != null);
            assertTrue(client.diagnostics().reason().startsWith("Verbindung abgelehnt"), client.diagnostics().reason());
            assertNull(client.diagnostics().lastDataAt());
        }

        try (var server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
             var client = new WinLaufenClient("localhost", server.getLocalPort(), store)) {
            server.setSoTimeout(5_000);
            client.start();
            try (var socket = server.accept(); var output = new ObjectOutputStream(socket.getOutputStream())) {
                output.writeObject("Uhr10:00:00");
                output.flush();
                await(() -> client.diagnostics().lastDataAt() != null);
                assertNull(client.diagnostics().reason(), "data arrives, nothing to explain");
                output.writeObject(Integer.valueOf(42));
                output.writeObject("Uhr10:00:01");
                output.flush();
                await(() -> client.diagnostics().rejectedLastMinute() == 1);
                assertEquals(SourceHealth.CONNECTED, store.get().state().sourceHealth(),
                        "a discarded object is a hint, not a state");
                assertEquals(0, client.diagnostics().reconnects());
            }
            await(() -> client.diagnostics().reason() != null);
            try (var again = server.accept(); var output = new ObjectOutputStream(again.getOutputStream())) {
                output.writeObject("Uhr10:00:02");
                output.flush();
                await(() -> client.diagnostics().reconnects() == 1);
                assertNotNull(client.diagnostics().lastDataAt());
            }
        }
    }

    /** #108: block data between two objects is skipped and counted; the connection stays. */
    @Test @Timeout(30)
    void blockDataBetweenObjectsKeepsTheConnection() throws Exception {
        var store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        try (var server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
             var client = new WinLaufenClient("localhost", server.getLocalPort(), store)) {
            server.setSoTimeout(5_000);
            client.start();
            try (var socket = server.accept(); var output = new ObjectOutputStream(socket.getOutputStream())) {
                output.writeObject("Uhr23:42:10");
                output.write(new byte[]{0x74, 0x00, 0x0b, 'U', 'h', 'r', '2', '3', ':', '4', '2', ':', '1', '1'});
                output.writeObject("Uhr23:42:12");
                output.flush();
                await(() -> client.diagnostics().rejectedLastMinute() == 1);
                await(() -> store.get().state().clockSample() != null
                        && "23:42:12".equals(store.get().state().clockSample().competitionTime()));
                assertEquals(0, client.diagnostics().reconnects(), "no reconnect after block data");
                assertEquals(SourceHealth.CONNECTED, store.get().state().sourceHealth());
            }
        }
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        for (int i = 0; i < 200 && !condition.getAsBoolean(); i++) {
            Thread.sleep(50);
        }
        assertTrue(condition.getAsBoolean(), "condition not reached");
    }
}
