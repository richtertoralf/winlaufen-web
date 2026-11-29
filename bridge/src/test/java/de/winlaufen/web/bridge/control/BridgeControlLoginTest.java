package de.winlaufen.web.bridge.control;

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
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #56: every write needs a sign-in, reading stays open, a missing accounts file locks writing only. */
class BridgeControlLoginTest {

    @TempDir Path temp;
    private Path configFile;
    private BridgeControlServer server;
    private final AtomicReference<BridgeConfig> current = new AtomicReference<>();

    @BeforeEach
    void start() throws Exception {
        configFile = temp.resolve("bridge.properties");
        Files.writeString(configFile, "source.host=192.168.95.198\noutputs.count=0\n");
        BridgeConfigStore store = new BridgeConfigStore(configFile);
        current.set(store.load());
        server = new BridgeControlServer("127.0.0.1", 0,
                new CanonicalStateStore(PresentationConfig.defaults(), null), store,
                StartListStore.besideConfig(configFile), current::get, List::of, current::set, List::of,
                () -> ProtocolVariant.UNKNOWN,
                new BridgeControlAccounts(BridgeControlAccounts.nextTo(configFile)));
        server.start();
    }

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void withoutAccountsReadingWorksAndWritingIsLockedWithTheRemedy() throws Exception {
        assertEquals(200, get("/api/v1/status").statusCode());
        assertEquals(200, get("/api/v1/config").statusCode());
        assertEquals(200, get("/").statusCode());

        HttpResponse<String> response = post(null);
        assertEquals(503, response.statusCode());
        assertTrue(response.body().contains("sudo winlaufen-web --reset-admin-password"), response.body());
        assertEquals("192.168.95.198", current.get().sourceHost(), "nothing was written");
    }

    @Test
    void writingNeedsTheRightCredentialsAndTheBrowserIsAskedForThem() throws Exception {
        BridgeControlAccounts.setPassword(BridgeControlAccounts.nextTo(configFile), "admin", "richtig-genug",
                BridgeControlAccounts.PasswordRules.DEFAULT);

        HttpResponse<String> anonymous = post(null);
        assertEquals(401, anonymous.statusCode());
        assertEquals("Basic realm=\"Bridge Control\", charset=\"UTF-8\"",
                anonymous.headers().firstValue("WWW-Authenticate").orElse(""));
        assertEquals(401, post(BridgeControlAccountsTest.basic("admin", "falsch")).statusCode());
        assertEquals("192.168.95.198", current.get().sourceHost());

        HttpResponse<String> signedIn = post(BridgeControlAccountsTest.basic("admin", "richtig-genug"));
        assertEquals(200, signedIn.statusCode(), signedIn.body());
        assertEquals("192.168.95.199", current.get().sourceHost());
        assertEquals(200, get("/api/v1/status").statusCode(), "reading still needs no sign-in");
    }

    private HttpResponse<String> post(String authorization) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(base() + "/api/v1/config"))
                .header("Origin", base())
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("sourceHost=192.168.95.199&targetCount=0"));
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(base() + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private String base() {
        return "http://127.0.0.1:" + server.port();
    }
}
