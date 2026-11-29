package de.winlaufen.web.bridge.control;

import de.winlaufen.web.bridge.source.winlaufen.ProtocolVariant;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.winlaufen.web.bridge.config.BridgeConfig;
import de.winlaufen.web.bridge.config.BridgeConfigStore;
import de.winlaufen.web.bridge.startlist.StartListStore;
import de.winlaufen.web.bridge.state.CanonicalStateStore;
import de.winlaufen.web.contract.PresentationConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The competition time zone is configured in {@code bridge.properties} and has no field on the
 * Bridge Control form.
 *
 * <p>That combination is exactly where such a value gets lost: saving the form rewrites the entire
 * configuration from what the handler passes on, so anything it forgets is gone from the file. This
 * test drives a real save over HTTP and checks the file afterwards.
 */
class BridgeControlConfigZoneTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @TempDir
    Path temp;

    private final AtomicReference<ProtocolVariant> protocolVariant =
            new AtomicReference<>(ProtocolVariant.UNKNOWN);
    private Path configFile;
    private BridgeConfigStore store;
    private BridgeControlServer server;
    private final AtomicReference<BridgeConfig> current = new AtomicReference<>();

    @BeforeEach
    void start() throws Exception {
        configFile = temp.resolve("bridge.properties");
        Files.writeString(configFile, """
                source.host=192.168.95.198
                competition.timezone=Europe/Berlin
                outputs.count=0
                """);
        store = new BridgeConfigStore(configFile);
        current.set(store.load());
        assertEquals("Europe/Berlin", current.get().competitionTimeZone());

        server = new BridgeControlServer("127.0.0.1", 0,
                new CanonicalStateStore(PresentationConfig.defaults(),
                        current.get().competitionTimeZone()),
                store, StartListStore.besideConfig(configFile),
                current::get, List::of, current::set, List::of, protocolVariant::get);
        server.start();
    }

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void protocolDiagnosisIsOnlyInLocalStatusAndWarningComesFromBackend() throws Exception {
        for (var variant : ProtocolVariant.values()) {
            protocolVariant.set(variant);
            var response = get("/api/v1/status");
            assertEquals(200, response.statusCode());
            JsonNode status = MAPPER.readTree(response.body());
            assertEquals(variant.name(), status.get("protocolVariant").asText());
            if (variant == ProtocolVariant.LEGACY) {
                assertEquals("Legacy-Protokoll erkannt – Update auf WinLaufen 18+ empfohlen.",
                        status.get("protocolWarning").asText());
            } else {
                assertTrue(status.get("protocolWarning").isNull());
            }
            assertTrue(!get("/api/v1/config").body().contains("protocolVariant"));
        }
        String html = get("/").body();
        String js = get("/assets/control.js").body();
        assertTrue(html.contains("id=\"protocol-variant\""));
        assertTrue(html.contains("id=\"protocol-warning\" class=\"warn\" hidden"));
        assertTrue(js.contains("CURRENT: 'Aktuell', LEGACY: 'Legacy'"));
        assertTrue(js.contains("UNKNOWN: 'Erkennung läuft'"));
        assertTrue(js.contains("protocolWarning.textContent = status.protocolWarning || '';"));
        assertTrue(js.contains("protocolWarning.hidden = !status.protocolWarning;"));
        assertTrue(!js.contains("Update auf WinLaufen"));
    }

    @Test
    void savingTheFormKeepsTheConfiguredCompetitionTimeZone() throws Exception {
        HttpResponse<String> response = post("sourceHost=192.168.95.198&showClub=on"
                + "&showAssociation=on&showShooting=on&targetCount=0");

        assertEquals(200, response.statusCode(), response.body());
        assertEquals("Europe/Berlin", current.get().competitionTimeZone());
        assertEquals("Europe/Berlin", store.load().competitionTimeZone());
        assertTrue(Files.readString(configFile).contains("competition.timezone=Europe/Berlin"));
    }

    /** #23: the zone is a technical parameter of the source, in the section „WinLaufen“. */
    @Test
    void theWinLaufenSectionOffersTheZone() throws Exception {
        String page = get("/").body();
        int section = page.indexOf("<h1>WinLaufen</h1>");
        int field = page.indexOf("name=\"competitionTimeZone\"");
        assertTrue(section > 0 && field > section && field < page.indexOf("</section>", section),
                "the field sits in the section WinLaufen, not in a section of its own");
        assertTrue(page.contains("placeholder=\"Europe/Berlin\""));
        assertTrue(get("/assets/control.js").body()
                .contains("form.elements.competitionTimeZone.value = config.competitionTimeZone || '';"));
        assertEquals("Europe/Berlin", new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(get("/api/v1/config").body()).get("competitionTimeZone").asText());
    }

    @Test
    void aZoneSetInBridgeControlIsSavedAndAppliesWithoutRestart() throws Exception {
        HttpResponse<String> response = post("sourceHost=192.168.95.198&showClub=on&targetCount=0"
                + "&competitionTimeZone=America%2FNew_York");

        assertEquals(200, response.statusCode(), response.body());
        assertEquals("America/New_York", current.get().competitionTimeZone());
        assertTrue(Files.readString(configFile).contains("competition.timezone=America/New_York"));
        assertTrue(response.body().contains("\"competitionTimeZone\":\"America/New_York\""));
    }

    @Test
    void anUnknownZoneIsRefusedBeforeAnythingIsSaved() throws Exception {
        String before = Files.readString(configFile);
        HttpResponse<String> response = post("sourceHost=192.168.95.199&targetCount=0"
                + "&competitionTimeZone=Europe%2FBerln");

        assertEquals(400, response.statusCode());
        assertTrue(response.body().contains("Unbekannte Wettkampf-Zeitzone"), response.body());
        assertEquals(before, Files.readString(configFile), "nothing is written");
        assertEquals("192.168.95.198", current.get().sourceHost(), "the rest of the form is not applied either");
    }

    @Test
    void anEmptyZoneReturnsToTheDefault() throws Exception {
        assertEquals(200, post("sourceHost=192.168.95.198&targetCount=0&competitionTimeZone=").statusCode());
        assertNull(current.get().competitionTimeZone());
        assertTrue(!Files.readString(configFile).contains("competition.timezone"));
    }

    /**
     * A mistyped zone is not a startup failure — every other function works — but it would shift
     * every time measurement. It falls back to the application default, never to whatever zone this
     * computer happens to be set to, and it says so where an organiser actually looks.
     */
    @Test
    void anUnusableZoneFallsBackToTheApplicationDefaultAndSaysSo() throws Exception {
        server.close();
        Files.writeString(configFile, """
                source.host=192.168.95.198
                competition.timezone=Europe/Berln
                outputs.count=0
                """);
        BridgeConfigStore.LoadResult loaded = new BridgeConfigStore(configFile).loadWithNotices();
        current.set(loaded.config());
        assertNull(current.get().competitionTimeZone());

        server = new BridgeControlServer("127.0.0.1", 0,
                new CanonicalStateStore(PresentationConfig.defaults(),
                        current.get().competitionTimeZone()),
                store, StartListStore.besideConfig(configFile),
                current::get, List::of, current::set, loaded::notices);
        server.start();

        JsonNode status = MAPPER.readTree(get("/api/v1/status").body());
        // The bridge runs, and it names the zone it really uses.
        assertEquals("Europe/Berlin", status.get("competitionTimeZone").get("zone").asText());
        assertEquals("APPLICATION_DEFAULT",
                status.get("competitionTimeZone").get("source").asText());

        // The warning has to name the bad value, the value that replaced it and where to fix it.
        String notices = status.get("notices").toString();
        assertTrue(notices.contains("Europe/Berln"), notices);
        assertTrue(notices.contains("Europe/Berlin"), notices);
        assertTrue(notices.contains("Bridge Control im Abschnitt „WinLaufen“"), notices);
    }

    /**
     * The normal German event: nothing configured, and the surface simply states the default.
     * There is nothing to warn about and nothing for an organiser to do.
     */
    @Test
    void withoutConfigurationTheDefaultIsShownWithoutAWarning() throws Exception {
        server.close();
        Files.writeString(configFile, "source.host=192.168.95.198\noutputs.count=0\n");
        BridgeConfigStore.LoadResult loaded = new BridgeConfigStore(configFile).loadWithNotices();
        current.set(loaded.config());

        server = new BridgeControlServer("127.0.0.1", 0,
                new CanonicalStateStore(PresentationConfig.defaults(),
                        current.get().competitionTimeZone()),
                store, StartListStore.besideConfig(configFile),
                current::get, List::of, current::set, loaded::notices);
        server.start();

        JsonNode status = MAPPER.readTree(get("/api/v1/status").body());
        assertEquals("Europe/Berlin", status.get("competitionTimeZone").get("zone").asText());
        assertEquals("APPLICATION_DEFAULT",
                status.get("competitionTimeZone").get("source").asText());
        assertEquals(0, status.get("notices").size());
    }

    @Test
    void aValidZoneIsReportedAsConfiguredAndWithoutNotices() throws Exception {
        JsonNode status = MAPPER.readTree(get("/api/v1/status").body());
        assertEquals("Europe/Berlin", status.get("competitionTimeZone").get("zone").asText());
        assertEquals("CONFIGURED", status.get("competitionTimeZone").get("source").asText());
        assertEquals(0, status.get("notices").size());
    }

    /** The surface has to have somewhere to put the notice, or the status field is pointless. */
    @Test
    void theSurfaceRendersConfigNotices() throws Exception {
        assertTrue(get("/").body().contains("config-notices"));
        assertTrue(get("/assets/ui-tokens.css").body().contains("--rp-bg"), "the token file is served");
        assertTrue(get("/assets/control.js").body().contains("showConfigNotices"));
        assertTrue(get("/").body().contains("competition-timezone"));

        String script = get("/assets/control.js").body();
        assertTrue(script.contains("showCompetitionTimeZone"));
        // Der Normalfall ist keine Warnung, sondern eine Angabe.
        assertTrue(script.contains("Standard für WinLaufen"), script.contains("Standard") + "");
    }

    @Test
    void outputsSaveIgnoresIncompleteSourceAndPreservesOtherConfiguration() throws Exception {
        BridgeConfig old = current.get();
        String target = "&targetCount=1&target.0.id=club&target.0.type=SELFHOST"
                + "&target.0.enabled=on&target.0.endpoint="
                + "wss://club.example/bridge/v1/channels/local&target.0.channelId=local";
        assertEquals(400, post("sourceHost=http://invalid" + target).statusCode());
        assertEquals(old, current.get());
        assertEquals(old, store.load());

        var response = post("scope=outputs&sourceHost=" + target);
        assertEquals(200, response.statusCode(), response.body());
        assertEquals(old.sourceHost(), current.get().sourceHost());
        assertEquals(old.presentation(), current.get().presentation());
        assertEquals(old.competitionTimeZone(), current.get().competitionTimeZone());
        assertEquals(current.get(), new BridgeConfigStore(configFile).load());
        JsonNode loaded = MAPPER.readTree(get("/api/v1/config").body());
        assertEquals("club", loaded.get("targets").get(0).get("id").asText());
        assertEquals(0, MAPPER.readTree(get("/api/v1/status").body()).get("outputs").size());

        BridgeConfig saved = current.get();
        assertEquals(400, post("scope=outputs" + target.replace("wss://club.example", "http://club.example"))
                .statusCode());
        assertEquals(saved, current.get());
        assertEquals(saved, store.load());
        assertEquals(400, post("scope=unknown&targetCount=0").statusCode());
    }

    @Test
    void outputsSaveKeepsAllInOneSourceAndLocalTarget() throws Exception {
        assertEquals(200, post("sourceHost=localhost&targetCount=1&target.0.id=local"
                + "&target.0.type=LOCAL&target.0.enabled=on"
                + "&target.0.endpoint=ws://127.0.0.1:44441/bridge/v1/channels/local"
                + "&target.0.channelId=local&target.0.secret=stored-local-secret").statusCode());
        BridgeConfig old = current.get();
        assertEquals(200, post("scope=outputs&targetCount=1&target.0.id=local"
                + "&target.0.type=LOCAL&target.0.enabled=on"
                + "&target.0.endpoint=ws://127.0.0.1:44441/bridge/v1/channels/local"
                + "&target.0.channelId=local").statusCode());
        assertEquals(old, current.get());
        assertEquals(old, store.load());
    }

    @Test
    void anUnconfiguredRemoteSourceSurvivesSaveReloadAndLaterConfiguration() throws Exception {
        assertEquals(200, post("sourceHost=&targetCount=0").statusCode());
        assertEquals("", store.load().sourceHost());
        assertEquals("", MAPPER.readTree(get("/api/v1/config").body()).get("sourceHost").asText());
        assertEquals(200, post("scope=outputs&targetCount=0").statusCode());
        assertEquals("", current.get().sourceHost());
        assertEquals(200, post("sourceHost=192.168.95.198&targetCount=0").statusCode());
        assertEquals("192.168.95.198", store.load().sourceHost());
    }

    @Test
    void concurrentOutputSavesKeepFileAndRuntimeConfigurationInSync() throws Exception {
        try (var executor = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            List<java.util.concurrent.Future<HttpResponse<String>>> saves = new java.util.ArrayList<>();
            for (int index = 0; index < 12; index++) {
                String body = "scope=outputs&targetCount=1&target.0.id=target-" + index
                        + "&target.0.type=SELFHOST&target.0.enabled=on"
                        + "&target.0.endpoint=wss://club.example/bridge/v1/channels/local"
                        + "&target.0.channelId=local";
                saves.add(executor.submit(() -> post(body)));
            }
            for (var save : saves) {
                assertEquals(200, save.get().statusCode());
            }
        }
        assertEquals(current.get(), store.load());
        assertEquals("192.168.95.198", current.get().sourceHost());
        assertEquals("Europe/Berlin", current.get().competitionTimeZone());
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
