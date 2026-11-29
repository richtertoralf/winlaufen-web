package de.winlaufen.web.bridge;

import de.winlaufen.web.bridge.control.BridgeControlAccounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #56: installer and operator commands; return codes 0 changed, 1 not changed, 2 invalid. */
class AccountCommandTest {

    @TempDir Path dir;

    @Test
    void theInstallerCreatesAdminOnceAndShowsThePasswordExactlyThen() throws Exception {
        Path config = dir.resolve("bridge.properties");
        var out = new ByteArrayOutputStream();

        assertEquals(0, AccountCommand.run(new String[]{"--create-initial-account"}, config, null,
                new PrintStream(out, true), System.err));
        String shown = out.toString().trim();
        assertTrue(shown.startsWith("Bridge Control: Benutzer admin, Passwort "), shown);
        String password = shown.substring(shown.lastIndexOf(' ') + 1);
        assertTrue(password.length() >= 16);
        Path file = BridgeControlAccounts.nextTo(config);
        assertFalse(Files.readString(file).contains(password), "only the hash is stored");
        assertEquals(BridgeControlAccounts.Check.ACCEPTED, new BridgeControlAccounts(file)
                .check(de.winlaufen.web.bridge.control.BridgeControlAccountsTestAccess.basic("admin", password)));

        var again = new ByteArrayOutputStream();
        assertEquals(1, AccountCommand.run(new String[]{"--create-initial-account"}, config, null,
                new PrintStream(again, true), System.err), "an existing account is never replaced");
        assertFalse(again.toString().contains("Passwort "));
    }

    @Test
    void withoutATerminalNothingChanges() {
        Path config = dir.resolve("bridge.properties");
        assertEquals(1, AccountCommand.run(new String[]{"--reset-admin-password"}, config, null,
                System.out, System.err));
        assertFalse(Files.exists(BridgeControlAccounts.nextTo(config)));
    }

    @Test
    void invalidParametersAreRejected() {
        Path config = dir.resolve("bridge.properties");
        assertEquals(2, AccountCommand.run(new String[]{"--reset-admin-password", "a", "b"}, config, null,
                System.out, System.err));
        assertEquals(2, AccountCommand.run(new String[]{"--unbekannt"}, config, null, System.out, System.err));
    }
}
