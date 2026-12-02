package de.winlaufen.web.bridge.control;

import de.winlaufen.web.bridge.config.BridgeConfig;
import de.winlaufen.web.bridge.config.BridgeConfigStore;
import de.winlaufen.web.bridge.source.winlaufen.ProtocolVariant;
import de.winlaufen.web.bridge.source.winlaufen.SourceDiagnostics;
import de.winlaufen.web.bridge.startlist.StartListStore;
import de.winlaufen.web.bridge.state.CanonicalStateStore;
import de.winlaufen.web.contract.PresentationConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #13, Weg B: Bridge Control marks a confirmed update for the command; it starts nothing itself. */
class BridgeControlUpdateRequestTest {

    private static final String SIGNED_IN = BridgeControlAccountsTest.basic("admin", "richtig-genug");

    @TempDir Path temp;
    private BridgeControlServer server;
    private final AtomicLong now = new AtomicLong();

    @AfterEach
    void stop() {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void theSignedInOperatorRequestsTheUpdateForOneMinute() throws Exception {
        start(true);
        assertTrue(status().contains("\"requestPending\":false"), status());

        assertEquals(401, post(null, origin()).statusCode(), "only after sign-in");
        assertEquals(403, post(SIGNED_IN, "http://example.org").statusCode(), "only from this page");
        assertTrue(status().contains("\"requestPending\":false"), "a refused request marks nothing");

        HttpResponse<String> accepted = post(SIGNED_IN, origin());
        assertEquals(200, accepted.statusCode(), accepted.body());
        assertTrue(accepted.body().contains("\"requestPending\":true"), accepted.body());
        assertTrue(status().contains("\"requestPending\":true"), "the command reads it without sign-in");

        now.set(TimeUnit.SECONDS.toNanos(61));
        assertTrue(status().contains("\"requestPending\":false"), "it expires by time alone");
    }

    @Test
    void underLinuxTheDialogNamesTheCommandAndThereIsNoRequest() throws Exception {
        start(false);

        assertEquals(404, post(SIGNED_IN, origin()).statusCode());
        assertTrue(status().contains("\"requestPending\":false"), status());
    }

    private void start(boolean windows) throws Exception {
        Path configFile = temp.resolve("bridge.properties");
        Files.writeString(configFile, "source.host=127.0.0.1\noutputs.count=0\n");
        BridgeControlAccounts.setPassword(BridgeControlAccounts.nextTo(configFile), "admin", "richtig-genug",
                BridgeControlAccounts.PasswordRules.DEFAULT);
        BridgeConfigStore store = new BridgeConfigStore(configFile);
        AtomicReference<BridgeConfig> current = new AtomicReference<>(store.load());
        server = new BridgeControlServer("127.0.0.1", 0,
                new CanonicalStateStore(PresentationConfig.defaults(), null), store,
                StartListStore.besideConfig(configFile), current::get, List::of, current::set, List::of,
                () -> ProtocolVariant.UNKNOWN,
                new BridgeControlAccounts(BridgeControlAccounts.nextTo(configFile)), SourceDiagnostics::none,
                new ResultAddresses(), new UpdateCheck("0.5.2", null, windows, now::get));
        server.start();
    }

    private String origin() {
        return "http://127.0.0.1:" + server.port();
    }

    private String status() throws Exception {
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(origin() + "/api/v1/status")).GET().build(),
                HttpResponse.BodyHandlers.ofString()).body();
    }

    private HttpResponse<String> post(String authorization, String origin) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(origin() + "/api/v1/update/request"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Origin", origin)
                .POST(HttpRequest.BodyPublishers.noBody());
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
