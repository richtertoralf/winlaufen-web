package de.winlaufen.web.bridge.control;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.winlaufen.web.bridge.config.BridgeConfig;
import de.winlaufen.web.bridge.config.BridgeConfigStore;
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
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** #26: the switch for recording the WinLaufen stream, saved with the section „WinLaufen verbinden“. */
class BridgeControlRecordingTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @TempDir
    Path temp;

    private Path configFile;
    private BridgeConfigStore store;
    private BridgeControlServer server;
    private final AtomicReference<BridgeConfig> current = new AtomicReference<>();
    private final AtomicReference<SourceDiagnostics> diagnostics =
            new AtomicReference<>(SourceDiagnostics.none());

    @BeforeEach
    void start() throws Exception {
        configFile = temp.resolve("bridge.properties");
        Files.writeString(configFile, "source.host=192.168.95.198\noutputs.count=0\n");
        store = new BridgeConfigStore(configFile);
        current.set(store.load());
        server = new BridgeControlServer("127.0.0.1", 0,
                new CanonicalStateStore(PresentationConfig.defaults(), null),
                store, StartListStore.besideConfig(configFile),
                current::get, List::of, current::set, List::of, () -> ProtocolVariant.UNKNOWN,
                null, diagnostics::get);
        server.start();
    }

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void theSwitchIsOffUntilSwitchedOnAndSitsInTheSectionWinLaufen() throws Exception {
        assertFalse(MAPPER.readTree(get("/api/v1/config").body()).get("sourceRecording").asBoolean());
        String page = get("/").body();
        int section = page.indexOf("<section id=\"source\">");
        int field = page.indexOf("name=\"sourceRecording\" form=\"config\"");
        assertTrue(section > 0 && field > section && field < page.indexOf("</section>", section),
                "the switch belongs to the source and is saved with it");
        assertTrue(page.contains("Die Dateien enthalten die\n      Teilnehmerdaten aus WinLaufen."));
        String script = get("/assets/control.js").body();
        assertTrue(script.contains("form.elements.sourceRecording.checked = config.sourceRecording === true;"));
        assertTrue(script.contains("Aufzeichnung läuft: ${value.recording}"));
    }

    @Test
    void switchingOnIsSavedAndAnotherSectionLeavesItAlone() throws Exception {
        assertEquals(200, post("scope=source&sourceHost=192.168.95.198&sourceRecording=on").statusCode());
        assertTrue(current.get().sourceRecording());
        assertTrue(Files.readString(configFile).contains("source.recording=true"));
        assertTrue(MAPPER.readTree(get("/api/v1/config").body()).get("sourceRecording").asBoolean());

        assertEquals(200, post("scope=presentation&showClub=on").statusCode());
        assertTrue(current.get().sourceRecording(), "the display section does not carry the switch");

        assertEquals(200, post("scope=source&sourceHost=192.168.95.198").statusCode());
        assertFalse(current.get().sourceRecording(), "an unticked box in its own section means off");
        assertFalse(Files.readString(configFile).contains("source.recording"));
    }

    @Test
    void switchingChangesTheFingerprintOfTheSourceSectionOnly() throws Exception {
        JsonNode before = MAPPER.readTree(get("/api/v1/config").body()).get("revisions");
        assertEquals(200, post("scope=source&sourceHost=192.168.95.198&sourceRecording=on").statusCode());
        JsonNode after = MAPPER.readTree(get("/api/v1/config").body()).get("revisions");
        assertNotEquals(before.get("source"), after.get("source"));
        assertEquals(before.get("presentation"), after.get("presentation"));
    }

    @Test
    void theStatusSaysWhatIsRecordedAndWhere() throws Exception {
        diagnostics.set(new SourceDiagnostics(null, null, 0, 0, "winlaufen-20261212T090000.000Z",
                null, "/var/lib/winlaufen-web/recordings"));
        JsonNode source = MAPPER.readTree(get("/api/v1/status").body()).get("sourceDiagnostics");
        assertEquals("winlaufen-20261212T090000.000Z", source.get("recording").asText());
        assertTrue(source.get("recordingProblem").isNull());
        assertEquals("/var/lib/winlaufen-web/recordings", source.get("recordingDirectory").asText());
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
