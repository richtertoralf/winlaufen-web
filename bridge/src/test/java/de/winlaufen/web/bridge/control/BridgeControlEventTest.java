package de.winlaufen.web.bridge.control;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.winlaufen.web.bridge.BridgeMainAccess;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * #193: the operator enters or overrides title, place and date of the event in Bridge Control.
 * Driven over HTTP like {@link BridgeControlConfigZoneTest}, because saving rewrites the whole file.
 */
class BridgeControlEventTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @TempDir
    Path temp;

    private Path configFile;
    private BridgeConfigStore store;
    private StartListStore startLists;
    private CanonicalStateStore state;
    private BridgeControlServer server;
    private final AtomicReference<BridgeConfig> current = new AtomicReference<>();

    @BeforeEach
    void start() throws Exception {
        configFile = temp.resolve("bridge.properties");
        Files.writeString(configFile, """
                source.host=192.168.95.198
                outputs.count=0
                presentation.eventTitle=Alter Titel
                """);
        store = new BridgeConfigStore(configFile);
        current.set(store.load());
        startLists = StartListStore.besideConfig(configFile);
        state = new CanonicalStateStore(PresentationConfig.defaults(), null);
        startLists.addListener(BridgeMainAccess.eventFollowsStartList(store, current, state));
        server = new BridgeControlServer("127.0.0.1", 0, state, store, startLists,
                current::get, List::of, current::set, List::of, () -> ProtocolVariant.UNKNOWN);
        server.start();
    }

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void theOperatorsEntriesAreSavedAndReturned() throws Exception {
        HttpResponse<String> response = post("sourceHost=192.168.95.198&targetCount=0"
                + "&eventTitle=" + enc("Vereinsmeisterschaft") + "&eventPlace=" + enc(" Musterberg ")
                + "&eventDate=");

        assertEquals(200, response.statusCode(), response.body());
        JsonNode event = MAPPER.readTree(response.body()).get("presentation").get("event");
        assertEquals("Vereinsmeisterschaft", event.get("title").asText());
        assertEquals("Musterberg", event.get("place").asText(), "entries are trimmed");
        assertEquals("", event.get("date").asText());
        assertEquals("OPERATOR", event.get("origins").get("title").asText());
        assertTrue(event.get("origins").get("date").isNull());
        String file = Files.readString(configFile);
        assertTrue(file.contains("presentation.eventTitle=Vereinsmeisterschaft"), file);
        assertFalse(file.contains("presentation.eventDate"), "an empty field stores nothing");
    }

    @Test
    void emptyFieldsReturnToTheCompetitionFile() throws Exception {
        assertEquals(200, post("sourceHost=192.168.95.198&targetCount=0&eventTitle=&eventPlace=&eventDate=")
                .statusCode());
        assertNull(current.get().presentation().event());
        assertFalse(Files.readString(configFile).contains("presentation.event"));
    }

    @Test
    void aPageWithoutTheFieldsKeepsTheStoredEntries() throws Exception {
        assertEquals(200, post("sourceHost=192.168.95.198&targetCount=0&showClub=on").statusCode());
        assertEquals("Alter Titel", current.get().presentation().event().title());
    }

    @Test
    void anOverlongEntryIsRefusedBeforeAnythingIsSaved() throws Exception {
        String before = Files.readString(configFile);
        HttpResponse<String> response = post("sourceHost=192.168.95.198&targetCount=0&eventTitle="
                + "x".repeat(1025));
        assertEquals(400, response.statusCode());
        assertTrue(response.body().contains("Veranstaltung"), response.body());
        assertEquals(before, Files.readString(configFile));
    }

    @Test
    void theFieldsSitInTheirOwnSectionOfTheConfigurationFormAndTheFileValuesShowAsHints() throws Exception {
        String page = get("/").body();
        // #133: the event has its own section in the competition area; the fields still belong to
        // the configuration form through form="config" and save as the scope "event".
        int section = page.indexOf("<section id=\"event\">");
        for (String field : new String[]{"name=\"eventTitle\" form=\"config\"",
                "name=\"eventPlace\" form=\"config\"", "name=\"eventDate\" form=\"config\""}) {
            int at = page.indexOf(field);
            assertTrue(section > 0 && at > section && at < page.indexOf("</section>", section), field);
        }
        assertTrue(page.substring(section, page.indexOf("</section>", section))
                .contains("data-scope=\"event\""), "the section saves on its own");
        assertTrue(page.contains("id=\"event-from-file\""));
        String js = get("/assets/control.js").body();
        assertTrue(js.contains("if (name !== 'event') form.elements[name].checked = checked;"),
                "the event is no checkbox");
        assertTrue(js.contains("form.elements.eventTitle.placeholder = event.title || '';"),
                "the competition file's value shows what an empty field displays");
    }

    @Test
    void aNewCompetitionForgetsTheOperatorsEntries() throws Exception {
        BridgeMainAccess.forgetOperatorEvent(store, current);
        assertNull(current.get().presentation().event());
        assertFalse(Files.readString(configFile).contains("presentation.event"));
    }

    /** #193: a title typed for the previous competition never stands above the next one. */
    @Test
    void aNewCompetitionFileReplacesTheOperatorsEntries() throws Exception {
        assertEquals(200, importFile("wtk/R12.wtk").statusCode());

        assertNull(current.get().presentation().event());
        assertFalse(Files.readString(configFile).contains("presentation.event"));
        var event = state.get().presentation().event();
        assertEquals("T-Wettkampftitel", event.title(), "the file's values are shown");
        assertEquals("IMPORT_WTK", event.origins().title());
    }

    @Test
    void anExportWithoutEventLeavesTheOperatorsEntries() throws Exception {
        assertEquals(200, importFile("startlist/winlaufen21-einzelstart.csv").statusCode());

        assertEquals("Alter Titel", current.get().presentation().event().title());
        assertEquals("OPERATOR", state.get().presentation().event().origins().title());
    }

    /**
     * An import from another window clears the entries; the open page must not save them again.
     * #229: the import changes the fingerprint of the event section, so every open page takes the
     * stored state over, or, with its own unsaved input there, says that it was saved elsewhere.
     */
    @Test
    void anImportThatClearsTheEntriesChangesTheEventFingerprint() throws Exception {
        String before = BridgeControlJson.revisions(current.get()).event();

        assertEquals(200, importFile("wtk/R12.wtk").statusCode());

        assertNotEquals(before, BridgeControlJson.revisions(current.get()).event());
        assertTrue(get("/assets/control.js").body().contains("followConfig(status.configRevisions);"));
    }

    private HttpResponse<String> importFile(String resource) throws Exception {
        byte[] content;
        try (var input = getClass().getResourceAsStream("/" + resource)) {
            content = input.readAllBytes();
        }
        String name = resource.substring(resource.lastIndexOf('/') + 1);
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(base() + "/api/v1/startlist?name=" + enc(name)))
                        .header("Origin", base())
                        .header("Content-Type", "application/octet-stream")
                        .POST(HttpRequest.BodyPublishers.ofByteArray(content)).build(),
                HttpResponse.BodyHandlers.ofString());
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
