package de.winlaufen.web.bridge.control;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.winlaufen.web.bridge.config.BridgeConfig;
import de.winlaufen.web.bridge.config.BridgeConfigStore;
import de.winlaufen.web.bridge.source.winlaufen.ProtocolVariant;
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
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * #229: Bridge Control from several browsers at once. The stored state of the bridge decides: each
 * section carries a fingerprint in the configuration and in the status, and a save with the
 * fingerprint of an older state is refused instead of overwriting a newer one unnoticed.
 */
class BridgeControlParallelTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @TempDir
    Path temp;

    private Path configFile;
    private BridgeConfigStore store;
    private BridgeControlServer server;
    private final AtomicReference<BridgeConfig> current = new AtomicReference<>();

    @BeforeEach
    void start() throws Exception {
        configFile = temp.resolve("bridge.properties");
        Files.writeString(configFile, """
                source.host=192.168.95.198
                outputs.count=0
                presentation.eventTitle=Vereinsmeisterschaft
                """);
        store = new BridgeConfigStore(configFile);
        current.set(store.load());
        StartListStore startLists = StartListStore.besideConfig(configFile);
        CanonicalStateStore state = new CanonicalStateStore(PresentationConfig.defaults(), null);
        server = new BridgeControlServer("127.0.0.1", 0, state, store, startLists,
                current::get, List::of, current::set, List::of, () -> ProtocolVariant.UNKNOWN);
        server.start();
    }

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void configurationAndStatusCarryTheSameFingerprintPerSection() throws Exception {
        JsonNode config = revisions(get("/api/v1/config"));
        JsonNode status = MAPPER.readTree(get("/api/v1/status").body()).get("configRevisions");

        assertEquals(config, status, "a page compares what it shows with what the status reports");
        for (String scope : List.of("source", "outputs", "presentation", "event")) {
            assertTrue(config.get(scope).asText().matches("[0-9a-f]{16}"), scope + ": " + config);
        }
        assertEquals(BridgeControlJson.revisions(current.get()), BridgeControlJson.revisions(store.load()),
                "the same stored configuration gives the same fingerprints, also after a restart");
    }

    @Test
    void aSaveChangesOnlyTheFingerprintOfItsSection() throws Exception {
        JsonNode before = revisions(get("/api/v1/config"));

        HttpResponse<String> saved = save("presentation", before, "&showClub=on");

        assertEquals(200, saved.statusCode(), saved.body());
        JsonNode after = revisions(saved);
        assertNotEquals(before.get("presentation"), after.get("presentation"));
        for (String scope : List.of("source", "outputs", "event")) {
            assertEquals(before.get(scope), after.get(scope), scope);
        }
    }

    @Test
    void aSaveFromAPageThatShowedAnOlderSectionIsRefused() throws Exception {
        JsonNode seenByBoth = revisions(get("/api/v1/config"));
        assertEquals(200, save("presentation", seenByBoth, "&showNation=on").statusCode());

        HttpResponse<String> stale = save("presentation", seenByBoth, "&showClub=on");

        assertEquals(409, stale.statusCode(), stale.body());
        assertTrue(stale.body().contains("Inzwischen an anderer Stelle gespeichert."), stale.body());
        assertTrue(current.get().presentation().showNation(), "the newer save stays");
        assertFalse(current.get().presentation().showClub());
        assertTrue(Files.readString(configFile).contains("presentation.showNation=true"), "and stays stored");

        HttpResponse<String> event = save("event", seenByBoth, "&eventTitle=" + enc("Kreismeisterschaft"));
        assertEquals(200, event.statusCode(), "another section is not held up: " + event.body());
        assertEquals("Kreismeisterschaft", current.get().presentation().event().title());

        JsonNode now = revisions(get("/api/v1/config"));
        assertEquals(200, save("presentation", now, "&showClub=on").statusCode(), "seen and knowingly replaced");
        assertTrue(current.get().presentation().showClub());
    }

    @Test
    void aSaveWithoutFingerprintIsNotChecked() throws Exception {
        assertEquals(200, post("scope=presentation&showClub=on").statusCode(),
                "scripts and older pages save as before");
        assertEquals(200, post("scope=all&sourceHost=192.168.95.198&targetCount=0&revision=veraltet").statusCode(),
                "the whole-page save has no single section to compare");
    }

    private HttpResponse<String> save(String scope, JsonNode revisions, String fields) throws Exception {
        return post("scope=" + scope + "&revision=" + revisions.get(scope).asText() + fields);
    }

    private static JsonNode revisions(HttpResponse<String> response) throws Exception {
        return MAPPER.readTree(response.body()).get("revisions");
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(base() + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String body) throws Exception {
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(base() + "/api/v1/config"))
                        .header("Origin", base())
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private String base() {
        return "http://127.0.0.1:" + server.port();
    }
}
