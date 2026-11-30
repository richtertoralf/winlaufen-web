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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * #98: a signed-in user changes their own password in the browser, with the old one checked again
 * and the same limits as {@code --reset-admin-password}. There is no reset without sign-in.
 */
class BridgeControlPasswordTest {

    private static final String OLD = "altes-passwort";

    @TempDir Path temp;
    private Path configFile;
    private Path accountsFile;
    private BridgeControlServer server;
    private BridgeControlAccounts accounts;
    private final AtomicReference<BridgeConfig> current = new AtomicReference<>();

    @BeforeEach
    void start() throws Exception {
        configFile = temp.resolve("bridge.properties");
        Files.writeString(configFile, "source.host=192.168.95.198\noutputs.count=0\n");
        accountsFile = BridgeControlAccounts.nextTo(configFile);
        BridgeControlAccounts.setPassword(accountsFile, "admin", OLD, BridgeControlAccounts.PasswordRules.DEFAULT);
        BridgeControlAccounts.setPassword(accountsFile, "sprecher", "sprecher-passwort",
                BridgeControlAccounts.PasswordRules.DEFAULT);
        BridgeConfigStore store = new BridgeConfigStore(configFile);
        current.set(store.load());
        accounts = new BridgeControlAccounts(accountsFile);
        server = new BridgeControlServer("127.0.0.1", 0,
                new CanonicalStateStore(PresentationConfig.defaults(), null), store,
                StartListStore.besideConfig(configFile), current::get, List::of, current::set, List::of,
                () -> ProtocolVariant.UNKNOWN, accounts);
        server.start();
    }

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void theSignedInUserChangesTheirPasswordWithoutARestart() throws Exception {
        HttpResponse<String> changed = change(BridgeControlAccountsTest.basic("admin", OLD), OLD,
                "neues-langes-passwort", "neues-langes-passwort");
        assertEquals(200, changed.statusCode(), changed.body());
        assertTrue(changed.body().contains("\"user\":\"admin\""), changed.body());

        assertEquals(BridgeControlAccounts.Check.ACCEPTED,
                accounts.check(BridgeControlAccountsTest.basic("admin", "neues-langes-passwort")));
        assertEquals(BridgeControlAccounts.Check.REJECTED, accounts.check(BridgeControlAccountsTest.basic("admin", OLD)));
        assertEquals(BridgeControlAccounts.Check.ACCEPTED,
                accounts.check(BridgeControlAccountsTest.basic("sprecher", "sprecher-passwort")),
                "other accounts stay as they are");
    }

    @Test
    void theOldPasswordIsCheckedAgain() throws Exception {
        HttpResponse<String> response = change(BridgeControlAccountsTest.basic("admin", OLD), "geraten",
                "neues-langes-passwort", "neues-langes-passwort");
        assertEquals(403, response.statusCode());
        assertTrue(response.body().contains("bisherige Passwort stimmt nicht"), response.body());
        assertEquals(BridgeControlAccounts.Check.ACCEPTED, accounts.check(BridgeControlAccountsTest.basic("admin", OLD)));
    }

    @Test
    void aUserChangesOnlyTheirOwnPassword() throws Exception {
        // Signed in as "sprecher", the old password of "admin" does not help.
        HttpResponse<String> response = change(BridgeControlAccountsTest.basic("sprecher", "sprecher-passwort"), OLD,
                "neues-langes-passwort", "neues-langes-passwort");
        assertEquals(403, response.statusCode());
        assertEquals(BridgeControlAccounts.Check.ACCEPTED, accounts.check(BridgeControlAccountsTest.basic("admin", OLD)));
    }

    @Test
    void theRepetitionMustMatch() throws Exception {
        HttpResponse<String> response = change(BridgeControlAccountsTest.basic("admin", OLD), OLD,
                "neues-langes-passwort", "neues-langes-passwrot");
        assertEquals(400, response.statusCode());
        assertTrue(response.body().contains("stimmen nicht überein"), response.body());
    }

    @Test
    void theLimitsOfTheConfigurationApply() throws Exception {
        Files.writeString(configFile, "auth.password_min_length=20\n", java.nio.file.StandardOpenOption.APPEND);
        HttpResponse<String> tooShort = change(BridgeControlAccountsTest.basic("admin", OLD), OLD,
                "nur-sechzehn-lang", "nur-sechzehn-lang");
        assertEquals(400, tooShort.statusCode());
        assertTrue(tooShort.body().contains("20 bis 1024 Zeichen"), tooShort.body());

        Files.writeString(configFile, "source.host=192.168.95.198\noutputs.count=0\n");
        HttpResponse<String> shortButAllowed = change(BridgeControlAccountsTest.basic("admin", OLD), OLD,
                "kurz1", "kurz1");
        assertEquals(200, shortButAllowed.statusCode(), shortButAllowed.body());
        assertTrue(shortButAllowed.body().contains("Kurze Passwörter"), "a short password gets a hint, not a block");
    }

    @Test
    void withoutSignInNothingChanges() throws Exception {
        HttpResponse<String> response = change(null, OLD, "neues-langes-passwort", "neues-langes-passwort");
        assertEquals(401, response.statusCode());
        assertEquals(BridgeControlAccounts.Check.ACCEPTED, accounts.check(BridgeControlAccountsTest.basic("admin", OLD)));
    }

    @Test
    void aForeignPageCannotChangeIt() throws Exception {
        HttpResponse<String> response = HttpClient.newHttpClient().send(
                request(BridgeControlAccountsTest.basic("admin", OLD), OLD, "neues-langes-passwort",
                        "neues-langes-passwort").header("Origin", "http://example.org").build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(403, response.statusCode());
        assertFalse(accounts.matches("admin", "neues-langes-passwort"));
    }

    private HttpResponse<String> change(String authorization, String old, String next, String repeat) throws Exception {
        return HttpClient.newHttpClient().send(request(authorization, old, next, repeat)
                .header("Origin", base()).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String authorization, String old, String next, String repeat) {
        String body = "oldPassword=" + encode(old) + "&newPassword=" + encode(next)
                + "&newPasswordRepeat=" + encode(repeat);
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base() + "/api/v1/password"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        return request;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String base() {
        return "http://127.0.0.1:" + server.port();
    }
}
