package de.winlaufen.web.liveserver;

import de.winlaufen.web.liveserver.config.LiveServerConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #12: the live server's --check resolves the configuration as the service does. */
class LiveConfigCheckTest {

    @TempDir Path dir;

    @Test
    void aValidConfigurationPassesWithoutPrintingTheSecret() throws Exception {
        Path approvals = dir.resolve("live-server-bridges");
        Files.writeString(approvals, "# leer\n");
        var out = new ByteArrayOutputStream();

        int result = LiveConfigCheck.run(() -> new LiveServerConfig("127.0.0.1", 44440, "127.0.0.1", 44441, "local",
                "eigenes-geheimnis-1234", approvals, dir.resolve("pending")), new PrintStream(out, true));

        assertEquals(0, result);
        assertTrue(out.toString().contains("0 freigegebene Bridge(s)"), out.toString());
        assertFalse(out.toString().contains("eigenes-geheimnis-1234"));
    }

    @Test
    void anInvalidValueIsAnInvalidConfiguration() {
        var out = new ByteArrayOutputStream();
        int result = LiveConfigCheck.run(() -> new LiveServerConfig("0.0.0.0", 44440, "0.0.0.0", 44441, "kein kanal!",
                null), new PrintStream(out, true));
        assertEquals(2, result);
        assertTrue(out.toString().contains("Ungültige Channel-ID"), out.toString());
    }

    @Test
    void theFormerDefaultKeyIsNamed() {
        var out = new ByteArrayOutputStream();
        LiveConfigCheck.run(() -> new LiveServerConfig("0.0.0.0", 44440, "0.0.0.0", 44441, "local",
                LiveServerConfig.DEFAULT_INGEST_SECRET), new PrintStream(out, true));
        assertTrue(out.toString().contains("früheren Standardschlüssel"), out.toString());
    }
}
