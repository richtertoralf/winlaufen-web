package de.winlaufen.web.bridge.control;

import de.winlaufen.web.bridge.config.OutputTargetConfig;
import de.winlaufen.web.bridge.config.OutputTargetType;
import de.winlaufen.web.bridge.output.OutputConnectionState;
import de.winlaufen.web.bridge.output.OutputTargetRuntime;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #126: which addresses Bridge Control offers for speakers and spectators, and which hints. */
class ResultAddressesTest {

    private static final OutputTargetConfig LOCAL = target("local", OutputTargetType.LOCAL, true,
            "ws://127.0.0.1:44441/bridge/v1/channels/local");
    private static final NetworkAdapters.Adapter WLAN =
            new NetworkAdapters.Adapter("wlp2s0", "WLAN", true, "192.168.1.30");

    @Test
    void offersTheNetworkAddressFirstAndThisComputerLast() {
        ResultAddresses.View view = ResultAddresses.view(List.of(LOCAL), List.of(connected("local")),
                List.of(WLAN), Map.of());

        assertEquals(List.of(
                new ResultAddresses.Address(ResultAddresses.Scope.NETWORK, "http://192.168.1.30:44440/", "WLAN",
                        true, null),
                new ResultAddresses.Address(ResultAddresses.Scope.THIS_COMPUTER, "http://localhost:44440/", null,
                        true, null)),
                view.addresses());
        assertEquals(List.of(), view.hints(), "nothing to explain in the normal case");
        assertTrue(view.offers("http://192.168.1.30:44440/"));
        assertFalse(view.offers("http://example.org/"), "only an offered address is known");
    }

    @Test
    void prefersRealAdaptersAndFallsBackToTheRestWhenThereIsNone() {
        NetworkAdapters.Adapter docker = new NetworkAdapters.Adapter("docker0", "docker0", false, "172.17.0.1");
        NetworkAdapters.Adapter bridge = new NetworkAdapters.Adapter("br0", "br0", false, "192.168.1.40");

        assertEquals(List.of(WLAN), ResultAddresses.forOtherDevices(List.of(docker, WLAN)),
                "a container network is no address for spectators while a real adapter exists");
        assertEquals(List.of(bridge), ResultAddresses.forOtherDevices(List.of(bridge)),
                "a server whose network runs over a bridge still gets its address, as in --status");
    }

    @Test
    void neverOffersLoopbackLinkLocalOrTheSameAddressTwice() {
        List<NetworkAdapters.Adapter> adapters = List.of(
                new NetworkAdapters.Adapter("lo", "lo", true, "127.0.0.1"),
                new NetworkAdapters.Adapter("eth0", "Ethernet", true, "169.254.10.20"),
                WLAN,
                new NetworkAdapters.Adapter("wlp2s0", "WLAN", true, "192.168.1.30"));

        assertEquals(List.of(WLAN), ResultAddresses.forOtherDevices(adapters));
    }

    @Test
    void withoutNetworkTheResultsAreOnlyOnThisComputer() {
        ResultAddresses.View view = ResultAddresses.view(List.of(LOCAL), List.of(connected("local")),
                List.of(), Map.of());

        assertEquals(List.of(new ResultAddresses.Address(ResultAddresses.Scope.THIS_COMPUTER,
                "http://localhost:44440/", null, true, null)), view.addresses());
        assertEquals(List.of("Keine Netzwerkverbindung: Die Ergebnisse sind nur auf diesem Computer sichtbar."),
                view.hints());
    }

    @Test
    void anAddressCountsAsUsableOnlyWhileTheResultDisplayIsConnected() {
        ResultAddresses.View view = ResultAddresses.view(List.of(LOCAL),
                List.of(runtime("local", OutputConnectionState.RETRY_WAIT)), List.of(WLAN), Map.of());

        assertTrue(view.addresses().stream().noneMatch(ResultAddresses.Address::usable));
        assertTrue(view.addresses().stream().allMatch(address -> "Ergebnisanzeige nicht verbunden".equals(address.note())),
                "each address says why it does not work right now");
        assertEquals(List.of("Die Ergebnisanzeige auf diesem Computer ist gerade nicht verbunden."), view.hints());
    }

    @Test
    void aPublicWindowsNetworkIsExplainedWithTheStepInTheSettings() {
        ResultAddresses.View view = ResultAddresses.view(List.of(LOCAL), List.of(connected("local")),
                List.of(WLAN), Map.of("192.168.1.30", new NetworkAdapters.WindowsProfile("WLAN", true)));

        assertEquals(1, view.hints().size());
        String hint = view.hints().get(0);
        assertTrue(hint.startsWith("Windows stuft das Netzwerk „WLAN“ als öffentlich ein."), hint);
        assertTrue(hint.contains("Einstellungen → Netzwerk und Internet → „WLAN“ → "
                + "Netzwerkprofiltyp „Privates Netzwerk“"), hint);
        assertFalse(view.addresses().get(0).usable(), "other devices cannot reach an address in a public network");
        assertEquals("Windows-Netzwerk „Öffentlich“: für andere Geräte gesperrt", view.addresses().get(0).note(),
                "the address itself is marked, not only the hint below the list");
        assertTrue(view.addresses().get(1).usable(), "on this computer it still works");

        assertEquals(List.of(), ResultAddresses.view(List.of(LOCAL), List.of(connected("local")),
                List.of(WLAN), Map.of("192.168.1.30", new NetworkAdapters.WindowsProfile("WLAN", false))).hints(),
                "a private or domain network needs no hint");
    }

    @Test
    void anUnusualLiveServerPortYieldsNoInventedAddress() {
        OutputTargetConfig local = target("local", OutputTargetType.LOCAL, true,
                "ws://127.0.0.1:9000/bridge/v1/channels/local");

        ResultAddresses.View view = ResultAddresses.view(List.of(local), List.of(connected("local")),
                List.of(WLAN), Map.of());

        assertEquals(List.of(), view.addresses());
        assertEquals(List.of("Die Adresse der Ergebnisanzeige hängt von der Konfiguration des Live Servers ab."),
                view.hints());
    }

    @Test
    void offersTheAddressOfEveryFurtherLiveServerBetweenNetworkAndThisComputer() {
        OutputTargetConfig internet = target("selfhost-ergebnisse", OutputTargetType.SELFHOST, true,
                "wss://lauf1.ergebnisse.example.org/bridge/v1/channels/lauf1");
        OutputTargetConfig lan = target("selfhost-lan", OutputTargetType.SELFHOST, true,
                "ws://192.168.1.50:44441/bridge/v1/channels/local");
        OutputTargetConfig off = target("selfhost-off", OutputTargetType.SELFHOST, false,
                "wss://alt.example.org/bridge/v1/channels/local");

        ResultAddresses.View view = ResultAddresses.view(List.of(LOCAL, internet, lan, off),
                List.of(connected("local"), connected("selfhost-ergebnisse"),
                        runtime("selfhost-lan", OutputConnectionState.AWAITING_APPROVAL)),
                List.of(WLAN), Map.of());

        assertEquals(List.of("http://192.168.1.30:44440/", "https://lauf1.ergebnisse.example.org/",
                        "http://192.168.1.50:44440/", "http://localhost:44440/"),
                view.addresses().stream().map(ResultAddresses.Address::url).toList());
        assertEquals(List.of(true, true, false, true),
                view.addresses().stream().map(ResultAddresses.Address::usable).toList(),
                "a further live server counts as usable only while its target is connected");
        assertEquals("Live-Server nicht verbunden", view.addresses().get(2).note());
    }

    @Test
    void aBridgeWithoutItsOwnResultDisplayOffersOnlyTheFurtherLiveServers() {
        OutputTargetConfig internet = target("selfhost-ergebnisse", OutputTargetType.SELFHOST, true,
                "wss://ergebnisse.example.org/bridge/v1/channels/local");

        ResultAddresses.View view = ResultAddresses.view(List.of(internet), List.of(connected("selfhost-ergebnisse")),
                List.of(WLAN), Map.of());

        assertEquals(List.of(new ResultAddresses.Address(ResultAddresses.Scope.LIVE_SERVER,
                "https://ergebnisse.example.org/", null, true, null)), view.addresses());
        assertEquals(List.of(), view.hints(), "no network hint without a result display on this computer");
    }

    @Test
    void derivesTheWebViewFromTheIngestEndpoint() {
        assertEquals("https://ergebnisse.example.org/",
                ResultAddresses.viewerUrl(URI.create("wss://ergebnisse.example.org/bridge/v1/channels/local")));
        assertEquals("https://ergebnisse.example.org:8443/",
                ResultAddresses.viewerUrl(URI.create("wss://ergebnisse.example.org:8443/bridge/v1/channels/local")));
        assertEquals("http://203.0.113.7:44440/",
                ResultAddresses.viewerUrl(URI.create("ws://203.0.113.7:44441/bridge/v1/channels/local")));
        assertNull(ResultAddresses.viewerUrl(URI.create("ws://203.0.113.7:9000/bridge/v1/channels/local")),
                "an unencrypted endpoint on another port has no known web view");
    }

    private static OutputTargetConfig target(String id, OutputTargetType type, boolean enabled, String endpoint) {
        return new OutputTargetConfig(id, type, enabled, URI.create(endpoint), "local", "geheim-genug-123");
    }

    private static OutputTargetRuntime connected(String id) {
        return runtime(id, OutputConnectionState.CONNECTED);
    }

    private static OutputTargetRuntime runtime(String id, OutputConnectionState state) {
        return new OutputTargetRuntime(id, state, null, -1, 0, null);
    }
}
