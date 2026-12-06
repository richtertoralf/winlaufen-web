package de.winlaufen.web.bridge;

import de.winlaufen.web.bridge.config.BridgeConfig;
import de.winlaufen.web.bridge.config.BridgeConfigStore;
import de.winlaufen.web.bridge.output.OutputTargetManager;
import de.winlaufen.web.bridge.startlist.StartListStore;
import de.winlaufen.web.bridge.state.CanonicalStateStore;
import de.winlaufen.web.contract.PresentationConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * #193 with #166: "Neuer Wettkampf" discards the operator's event entries, but only once the new
 * start list is persisted. If that fails, nothing else changes, the entries included.
 */
class NewCompetitionEventTest {

    @TempDir
    Path temp;

    private BridgeConfigStore store;
    private final AtomicReference<BridgeConfig> config = new AtomicReference<>();
    private final CanonicalStateStore state = new CanonicalStateStore(PresentationConfig.defaults(), null);

    private Path configWithEntry() throws IOException {
        Path file = temp.resolve("bridge.properties");
        Files.writeString(file, "source.host=127.0.0.1\noutputs.count=0\npresentation.eventTitle=Stadtlauf\n");
        store = new BridgeConfigStore(file);
        config.set(store.load());
        return file;
    }

    @Test
    void aSuccessfulNewCompetitionDiscardsTheEntriesAndPublishesWithoutThem() throws Exception {
        Path file = configWithEntry();
        StartListStore startLists = StartListStore.besideConfig(file);
        var publishEvent = BridgeMain.eventFollowsStartList(store, config, state);
        startLists.addListener(publishEvent);

        BridgeMain.newCompetition(new OutputTargetManager(List.of(), "s", state, startLists), startLists,
                state, null, () -> {
                    BridgeMain.dropOperatorEvent(store, config);
                    publishEvent.accept(startLists.current());
                });

        assertNull(config.get().presentation().event());
        assertFalse(Files.readString(file).contains("presentation.event"));
        assertNull(state.get().presentation().event(), "the display no longer shows the entry");
    }

    @Test
    void aNewCompetitionThatCannotBePersistedKeepsTheEntries() throws Exception {
        Path file = configWithEntry();
        // The start list cannot be written: its path is a directory that is not empty.
        Path blocked = temp.resolve("startlist.properties");
        Files.createDirectories(blocked.resolve("inside"));
        StartListStore startLists = StartListStore.emptyAt(blocked);

        assertThrows(IOException.class, () -> BridgeMain.newCompetition(
                new OutputTargetManager(List.of(), "s", state, startLists), startLists, state, null,
                () -> BridgeMain.dropOperatorEvent(store, config)));

        assertEquals("Stadtlauf", config.get().presentation().event().title());
        assertTrue(Files.readString(file).contains("presentation.eventTitle=Stadtlauf"));
    }
}
