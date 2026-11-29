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

/** #12: the bridge's --check reads with the service's code, changes nothing, prints no secret. */
class ConfigCheckTest {

    @TempDir Path dir;

    @Test
    void aValidConfigurationPassesAndNoSecretIsPrinted() throws Exception {
        Path config = dir.resolve("bridge.properties");
        Files.writeString(config, """
                source.host=192.168.95.20
                outputs.count=1
                outputs.0.id=local
                outputs.0.type=LOCAL
                outputs.0.enabled=true
                outputs.0.endpoint=ws://127.0.0.1:44441/bridge/v1/channels/local
                outputs.0.channelId=local
                outputs.0.secret=ein-geheimer-schluessel-1234
                """);
        BridgeControlAccounts.setPassword(BridgeControlAccounts.nextTo(config), "admin", "passwort-1234",
                BridgeControlAccounts.PasswordRules.DEFAULT);
        String before = Files.readString(config);

        var out = new ByteArrayOutputStream();
        assertEquals(0, ConfigCheck.run(config, new PrintStream(out, true)));

        assertTrue(out.toString().contains("OK: " + config), out.toString());
        assertFalse(out.toString().contains("ein-geheimer-schluessel-1234"), "no secret in the output");
        assertEquals(before, Files.readString(config), "nothing is written");
    }

    @Test
    void invalidValuesAreAnInvalidConfiguration() throws Exception {
        Path config = dir.resolve("bridge.properties");
        Files.writeString(config, "source.host=http://falsch\noutputs.count=0\n");
        assertEquals(2, ConfigCheck.run(config, new PrintStream(new ByteArrayOutputStream(), true)));

        Files.writeString(config, "outputs.count=0\nauth.password_min_length=50\nauth.password_max_length=10\n");
        var out = new ByteArrayOutputStream();
        assertEquals(2, ConfigCheck.run(config, new PrintStream(out, true)));
        assertTrue(out.toString().contains("5 bis 1024"), out.toString());
    }

    @Test
    void aMissingFileIsInvalidAndMissingAccountsAreAHint() throws Exception {
        assertEquals(2, ConfigCheck.run(dir.resolve("fehlt.properties"), new PrintStream(new ByteArrayOutputStream(), true)));

        Path config = dir.resolve("bridge.properties");
        Files.writeString(config, "outputs.count=0\n");
        var out = new ByteArrayOutputStream();
        assertEquals(0, ConfigCheck.run(config, new PrintStream(out, true)));
        assertTrue(out.toString().contains("Speichern in Bridge Control ist gesperrt"), out.toString());
    }

    @Test
    void anInvalidConfigurationOutranksATechnicalError() {
        assertEquals(2, ConfigCheck.combine(1, 2));
        assertEquals(2, ConfigCheck.combine(2, 0));
        assertEquals(1, ConfigCheck.combine(1, 0));
        assertEquals(0, ConfigCheck.combine(0, 0));
    }
}
