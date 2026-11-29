package de.winlaufen.web.bridge.output;

import org.junit.jupiter.api.Test;

import javax.net.ssl.SSLParameters;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * #14: {@code wss} is verified by the client library — the default trust store and, through its
 * {@code onSetSSLParameters}, the host name. The bridge must never weaken that, so its client
 * does not override the hook (verified end to end on 29.11.2026 through nginx: an untrusted
 * certificate and a non-matching host name are both refused, with no fallback to {@code ws}).
 */
class OutputTlsVerificationTest {

    @Test
    void theBridgeClientKeepsTheLibrarysHostNameVerification() throws Exception {
        Class<?> client = Class.forName(WebSocketOutputAdapter.class.getName() + "$Client");
        assertThrows(NoSuchMethodException.class,
                () -> client.getDeclaredMethod("onSetSSLParameters", SSLParameters.class));
        assertThrows(NoSuchMethodException.class,
                () -> client.getDeclaredMethod("setSocketFactory", javax.net.SocketFactory.class));
    }
}
