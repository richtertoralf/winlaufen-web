package de.winlaufen.web.bridge.control;

import de.winlaufen.web.bridge.config.BridgeConfig;
import de.winlaufen.web.bridge.config.BridgeConfigStore;
import de.winlaufen.web.bridge.output.OutputConnectionState;
import de.winlaufen.web.bridge.output.OutputTargetRuntime;
import de.winlaufen.web.bridge.source.winlaufen.ProtocolVariant;
import de.winlaufen.web.bridge.source.winlaufen.SourceDiagnostics;
import de.winlaufen.web.bridge.startlist.StartListStore;
import de.winlaufen.web.bridge.state.CanonicalStateStore;
import de.winlaufen.web.contract.PresentationConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #126: the status carries the result addresses, and the QR code exists only for those. */
class BridgeControlResultAddressesTest {

    @TempDir Path temp;
    private BridgeControlServer server;

    @BeforeEach
    void start() throws Exception {
        Path configFile = temp.resolve("bridge.properties");
        Files.writeString(configFile, """
                source.host=127.0.0.1
                outputs.count=1
                outputs.0.id=local
                outputs.0.type=LOCAL
                outputs.0.enabled=true
                outputs.0.endpoint=ws://127.0.0.1:44441/bridge/v1/channels/local
                outputs.0.channelId=local
                outputs.0.secret=geheim-genug-123
                """);
        BridgeConfigStore store = new BridgeConfigStore(configFile);
        AtomicReference<BridgeConfig> current = new AtomicReference<>(store.load());
        List<OutputTargetRuntime> runtimes = List.of(
                new OutputTargetRuntime("local", OutputConnectionState.CONNECTED, null, -1, 0, null));
        ResultAddresses addresses = new ResultAddresses(
                () -> List.of(new NetworkAdapters.Adapter("wlp2s0", "WLAN", true, "192.168.1.30")), Map::of);
        server = new BridgeControlServer("127.0.0.1", 0,
                new CanonicalStateStore(PresentationConfig.defaults(), null), store,
                StartListStore.besideConfig(configFile), current::get, () -> runtimes, current::set, List::of,
                () -> ProtocolVariant.UNKNOWN, null, SourceDiagnostics::none, addresses);
        server.start();
    }

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void theStatusNamesTheAddressForOtherDevicesWithoutSignIn() throws Exception {
        HttpResponse<String> status = get("/api/v1/status");

        assertEquals(200, status.statusCode());
        assertTrue(status.body().contains("\"resultAddresses\":{\"addresses\":[{\"scope\":\"NETWORK\","
                + "\"url\":\"http://192.168.1.30:44440/\",\"adapter\":\"WLAN\",\"usable\":true,\"note\":null}"),
                status.body());
        assertTrue(status.body().contains("\"url\":\"http://localhost:44440/\""), status.body());
    }

    @Test
    void theQrCodeExistsForAnOfferedAddressOnly() throws Exception {
        HttpResponse<String> offered = get("/api/v1/qr?url="
                + URLEncoder.encode("http://192.168.1.30:44440/", StandardCharsets.UTF_8));
        assertEquals(200, offered.statusCode());
        assertEquals("image/svg+xml; charset=utf-8", offered.headers().firstValue("Content-Type").orElse(""));
        assertTrue(offered.body().startsWith("<?xml") && offered.body().contains("<svg"), offered.body());

        assertEquals(404, get("/api/v1/qr?url="
                + URLEncoder.encode("https://example.org/", StandardCharsets.UTF_8)).statusCode(),
                "no general QR service for any text");
        assertEquals(404, get("/api/v1/qr").statusCode());
    }

    private HttpResponse<String> get(String path) throws Exception {
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
