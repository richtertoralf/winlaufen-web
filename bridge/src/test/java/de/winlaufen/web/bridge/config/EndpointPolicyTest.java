package de.winlaufen.web.bridge.config;

import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EndpointPolicyTest {

    @Test
    void plaintextIsAllowedForLoopbackAndLanAddressLiterals() {
        assertDoesNotThrow(() -> target(OutputTargetType.LOCAL, "ws://127.0.0.1:44441/x"));
        assertDoesNotThrow(() -> target(OutputTargetType.LOCAL, "ws://localhost:44441/x"));
        assertDoesNotThrow(() -> target(OutputTargetType.LOCAL, "ws://[::1]:44441/x"));
        assertDoesNotThrow(() -> target(OutputTargetType.SELFHOST, "ws://192.168.1.20:44441/x"));
        assertDoesNotThrow(() -> target(OutputTargetType.SELFHOST, "ws://10.77.0.18:44441/x"));
        assertDoesNotThrow(() -> target(OutputTargetType.SELFHOST, "ws://172.16.3.4:44441/x"));
        assertDoesNotThrow(() -> target(OutputTargetType.SELFHOST, "ws://169.254.4.5:44441/x"));
    }

    /** The temporary self-hosted presentation node on a rented cloud VM without a domain. */
    @Test
    void plaintextIsAllowedForASelfhostServerAtAPublicIpAddress() {
        assertDoesNotThrow(() -> target(OutputTargetType.SELFHOST, "ws://203.0.113.7:44441/x"));
        assertDoesNotThrow(() -> target(OutputTargetType.SELFHOST, "ws://[2001:db8::7]:44441/x"));
    }

    /** #14: LAN and Internet are alike; the operator chooses ws or wss with the address. */
    @Test
    void plaintextIsAllowedForEveryTypeExceptRichterProjectsAndEveryHost() {
        assertDoesNotThrow(() -> target(OutputTargetType.SELFHOST, "ws://liveserver.example.com/x"));
        assertDoesNotThrow(() -> target(OutputTargetType.LOCAL, "ws://liveserver.local:44441/x"));
        assertDoesNotThrow(() -> target(OutputTargetType.LOCAL, "ws://203.0.113.7:44441/x"));
        assertThrows(IllegalArgumentException.class,
                () -> target(OutputTargetType.RICHTER_PROJECTS, "ws://203.0.113.7:44441/x"));
    }

    @Test
    void everyPlaintextTargetBeyondThisComputerCarriesAWarningInLanAndInternetAlike() {
        for (String endpoint : new String[]{"ws://203.0.113.7:44441/x", "ws://192.168.1.20:44441/x",
                "ws://liveserver.example.com/x"}) {
            assertEquals(EndpointPolicy.PLAINTEXT_WARNING,
                    EndpointPolicy.transportWarning(OutputTargetType.SELFHOST, URI.create(endpoint)), endpoint);
        }
        assertTrue(EndpointPolicy.PLAINTEXT_WARNING.contains("Verbindungsschlüssel"),
                "the warning names what is exposed: the key, and with it the right to write");
    }

    @Test
    void loopbackAndEncryptedTargetsAreNotWarnedAbout() {
        assertNull(EndpointPolicy.transportWarning(OutputTargetType.LOCAL,
                URI.create("ws://127.0.0.1:44441/x")));
        assertNull(EndpointPolicy.transportWarning(OutputTargetType.LOCAL,
                URI.create("ws://localhost:44441/x")));
        assertNull(EndpointPolicy.transportWarning(OutputTargetType.SELFHOST,
                URI.create("wss://liveserver.example.com/x")));
        assertNull(EndpointPolicy.transportWarning(OutputTargetType.LOCAL, null));
    }

    /** A wildcard or multicast address does not name a reachable live server. */
    @Test
    void wildcardAndMulticastAddressesAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> target(OutputTargetType.SELFHOST, "ws://0.0.0.0:44441/x"));
        assertThrows(IllegalArgumentException.class,
                () -> target(OutputTargetType.SELFHOST, "ws://224.0.0.1:44441/x"));
    }

    @Test
    void encryptedEndpointsAreAlwaysAllowedAndRichterProjectsRequiresThem() {
        assertDoesNotThrow(() -> target(OutputTargetType.SELFHOST, "wss://liveserver.example.com/x"));
        assertDoesNotThrow(() -> target(OutputTargetType.RICHTER_PROJECTS, "wss://live.example/x"));
        assertThrows(IllegalArgumentException.class,
                () -> target(OutputTargetType.RICHTER_PROJECTS, "ws://127.0.0.1:44441/x"));
        assertThrows(IllegalArgumentException.class,
                () -> target(OutputTargetType.RICHTER_PROJECTS, "ws://live.example/x"));
    }

    @Test
    void rejectsNonWebSocketSchemesAndMissingHosts() {
        assertThrows(IllegalArgumentException.class,
                () -> target(OutputTargetType.LOCAL, "http://127.0.0.1:44441/x"));
        assertThrows(IllegalArgumentException.class,
                () -> target(OutputTargetType.SELFHOST, "http://203.0.113.7:44441/x"));
        assertThrows(IllegalArgumentException.class,
                () -> target(OutputTargetType.LOCAL, "file:///etc/passwd"));
        assertThrows(IllegalArgumentException.class,
                () -> EndpointPolicy.validate(OutputTargetType.LOCAL, null));
    }

    @Test
    void hostClassificationNeverResolvesNames() {
        assertTrue(EndpointPolicy.isLoopback("127.0.0.1"));
        assertTrue(EndpointPolicy.isLoopback("localhost"));
        assertTrue(EndpointPolicy.isLoopback("[::1]"));
        assertTrue(!EndpointPolicy.isLoopback("192.168.1.20"));
        assertTrue(!EndpointPolicy.isLoopback("example.com"), "a name is never resolved");
        assertTrue(EndpointPolicy.isWildcardOrMulticast("0.0.0.0"));
        assertTrue(EndpointPolicy.isWildcardOrMulticast("224.0.0.1"));
        assertTrue(!EndpointPolicy.isWildcardOrMulticast("example.com"));
        assertTrue(!EndpointPolicy.isWildcardOrMulticast("8.8.8.8"));
    }

    private static OutputTargetConfig target(OutputTargetType type, String endpoint) {
        return new OutputTargetConfig("t", type, true, URI.create(endpoint), "local", "12345678");
    }
}
