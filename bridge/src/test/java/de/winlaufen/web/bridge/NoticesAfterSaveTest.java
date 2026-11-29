package de.winlaufen.web.bridge;

import de.winlaufen.web.bridge.config.BridgeConfigStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #23: a notice about an unusable zone disappears once a valid zone has been saved. */
class NoticesAfterSaveTest {

    @TempDir Path dir;

    @Test
    void theFileAsItNowStandsDecides() throws Exception {
        Path file = dir.resolve("bridge.properties");
        Files.writeString(file, "competition.timezone=Europe/Berln\noutputs.count=0\n");
        BridgeConfigStore store = new BridgeConfigStore(file);
        var loaded = store.loadWithNotices();
        assertEquals(1, loaded.notices().size(), loaded.notices().toString());

        store.save(new de.winlaufen.web.bridge.config.BridgeConfig(loaded.config().sourceType(),
                loaded.config().sourceHost(), loaded.config().controlBindAddress(), loaded.config().controlPort(),
                loaded.config().targets(), loaded.config().presentation(), "Europe/Vienna"));

        assertTrue(BridgeMain.noticesAfterSave(store, loaded.notices()).isEmpty());
    }
}
