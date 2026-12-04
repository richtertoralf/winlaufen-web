package de.winlaufen.web.bridge.control;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.winlaufen.web.bridge.config.BridgeConfig;
import de.winlaufen.web.bridge.config.BridgeConfigStore;
import de.winlaufen.web.bridge.source.winlaufen.ProtocolVariant;
import de.winlaufen.web.bridge.source.winlaufen.ResultBlock;
import de.winlaufen.web.bridge.source.winlaufen.SourceDiagnostics;
import de.winlaufen.web.bridge.startlist.CanonicalStartList;
import de.winlaufen.web.bridge.startlist.StartListParser;
import de.winlaufen.web.bridge.startlist.StartListStore;
import de.winlaufen.web.bridge.state.CanonicalStateStore;
import de.winlaufen.web.contract.PresentationConfig;
import de.winlaufen.web.contract.SourceHealth;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * #166: the operator's new competition through real HTTP, with sign-in, Origin and content type.
 * The action behind it is the bridge's own sequence without the output streams: start list first,
 * then the competition.
 */
class BridgeControlNewCompetitionTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String SIGNED_IN = BridgeControlAccountsTest.basic("admin", "richtig-genug");
    private static final String PREVIOUS = """
            StNr,Klasse,Name,Vorname
            1,Männer,ALT,Anton
            6,Frauen,ALT,Berta
            """;
    private static final String NEXT = """
            StNr,Klasse,Name,Vorname
            1,Männer,NEU,Carl
            """;

    @TempDir Path temp;
    private BridgeControlServer server;
    private CanonicalStateStore state;
    private StartListStore startLists;
    private final AtomicInteger actions = new AtomicInteger();

    @BeforeEach
    void start() throws Exception {
        Path configFile = temp.resolve("bridge.properties");
        Files.writeString(configFile, "source.host=127.0.0.1\noutputs.count=0\n");
        BridgeControlAccounts.setPassword(BridgeControlAccounts.nextTo(configFile), "admin", "richtig-genug",
                BridgeControlAccounts.PasswordRules.DEFAULT);
        BridgeConfigStore store = new BridgeConfigStore(configFile);
        AtomicReference<BridgeConfig> current = new AtomicReference<>(store.load());
        state = new CanonicalStateStore(PresentationConfig.defaults(), null);
        state.health(SourceHealth.CONNECTED);
        state.result(new ResultBlock("Standardwettkampf", 1, new String[]{"Männer", "Frauen"},
                new int[]{0, 0}, 0, 0, 0, 0, List.of(List.of("1", "1")), List.of("Rang", "StNr")));
        startLists = StartListStore.besideConfig(configFile);
        startLists.replace(StartListParser.parse(PREVIOUS.getBytes(StandardCharsets.UTF_8), "A.csv"));
        server = new BridgeControlServer("127.0.0.1", 0, state, store, startLists, current::get, List::of,
                current::set, List::of, () -> ProtocolVariant.UNKNOWN,
                new BridgeControlAccounts(BridgeControlAccounts.nextTo(configFile)), SourceDiagnostics::none,
                new ResultAddresses(), UpdateCheck.disabled(), parsed -> {
                    actions.incrementAndGet();
                    CanonicalStartList adopted = startLists.restart(parsed);
                    state.newCompetition();
                    return adopted;
                });
        server.start();
    }

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void withoutAFileResultsAndStartListAreCleared() throws Exception {
        HttpResponse<String> response = post(SIGNED_IN, origin(), null, new byte[0], "application/octet-stream");

        assertEquals(200, response.statusCode(), response.body());
        JsonNode result = MAPPER.readTree(response.body());
        assertEquals(0, result.get("generation").asLong());
        assertEquals(0, result.get("entryCount").asInt());
        assertNull(state.get().state().competition());
        assertTrue(state.get().state().competitionCleared());
        assertFalse(startLists.current().isPresent());
    }

    @Test
    void withAFileTheNewStartListFollowsTheReset() throws Exception {
        HttpResponse<String> response = post(SIGNED_IN, origin(), "B.csv",
                NEXT.getBytes(StandardCharsets.UTF_8), "application/octet-stream");

        assertEquals(200, response.statusCode(), response.body());
        JsonNode result = MAPPER.readTree(response.body());
        assertEquals(1, result.get("generation").asLong());
        assertEquals(1, result.get("entryCount").asInt());
        assertEquals(1, result.get("classCount").asInt());
        assertEquals("UTF-8", result.get("encoding").asText());
        assertNull(state.get().state().competition());
        assertEquals("Carl", startLists.current().find("Männer", "1").firstName());
        assertNull(startLists.current().find("Frauen", "6"));
    }

    @Test
    void anUnusableFileChangesNothing() throws Exception {
        HttpResponse<String> response = post(SIGNED_IN, origin(), "B.pdf",
                "kein Export".getBytes(StandardCharsets.UTF_8), "application/octet-stream");

        assertEquals(400, response.statusCode(), response.body());
        assertTrue(response.body().contains("Nicht unterstütztes Startlistenformat"), response.body());
        assertUnchanged();
    }

    @Test
    void aBodyWithoutANameIsRefused() throws Exception {
        HttpResponse<String> response = post(SIGNED_IN, origin(), null,
                NEXT.getBytes(StandardCharsets.UTF_8), "application/octet-stream");

        assertEquals(400, response.statusCode(), response.body());
        assertUnchanged();
    }

    @Test
    void onlyASignedInOperatorFromThisPageWithTheRightTypeMayStartIt() throws Exception {
        assertEquals(401, post(null, origin(), null, new byte[0], "application/octet-stream").statusCode());
        assertEquals(403, post(SIGNED_IN, "http://example.org", null, new byte[0],
                "application/octet-stream").statusCode());
        assertEquals(415, post(SIGNED_IN, origin(), null, new byte[0],
                "application/x-www-form-urlencoded").statusCode());
        assertUnchanged();
    }

    private void assertUnchanged() {
        assertEquals(0, actions.get(), "the action never ran");
        assertNotNull(state.get().state().competition());
        assertFalse(state.get().state().competitionCleared());
        assertEquals(1, startLists.current().generation());
        assertEquals("Anton", startLists.current().find("Männer", "1").firstName());
    }

    private String origin() {
        return "http://127.0.0.1:" + server.port();
    }

    private HttpResponse<String> post(String authorization, String origin, String name, byte[] body,
                                      String contentType) throws Exception {
        String query = name == null ? "" : "?name=" + name;
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(origin() + "/api/v1/competition/new" + query))
                .header("Content-Type", contentType)
                .header("Origin", origin)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body));
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
