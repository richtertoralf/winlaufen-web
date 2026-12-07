package de.winlaufen.web.bridge;

import de.winlaufen.web.bridge.source.winlaufen.ResultBlock;
import de.winlaufen.web.bridge.startlist.StartListParser;
import de.winlaufen.web.bridge.startlist.StartListStore;
import de.winlaufen.web.bridge.state.CanonicalStateStore;
import de.winlaufen.web.contract.PresentationConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * #199: a result table of a heat releases that heat in the stored start list, as the bridge wires
 * it to the competition state. Results of another competition type release nothing, and the same
 * result releases only once.
 */
class HeatReleaseWiringTest {

    @TempDir
    Path temp;

    private static ResultBlock block(String type, int heat) {
        return new ResultBlock(type, 1, new String[]{"Herren 21"}, new int[]{0}, 0, 0, heat, 0,
                List.of(List.of("1", "1", "0:03:10.0")), List.of("Rang", "StNr", "Gesamtzeit"));
    }

    @Test
    void aHeatWithResultsIsReleasedOnceAndOnlyForACompetitionWithHeats() throws Exception {
        StartListStore store = StartListStore.open(temp.resolve("startlist.properties"));
        store.replace(StartListParser.parse(("StNr;Klasse;Startzeit Heat 1;Startzeit Heat 2\n"
                + "1;Herren 21;17:40:00;18:00:00\n").getBytes(StandardCharsets.UTF_8), "ts.csv"));
        CanonicalStateStore state = new CanonicalStateStore(PresentationConfig.defaults(), null);
        // The bridge hands the release to a thread of its own; the test runs it at once.
        BridgeMain.releaseHeatsOnResults(state, store, Runnable::run);

        state.result(block("Standardwettkampf", 1));
        assertEquals(Set.of(), store.current().release().results());
        assertEquals(1, store.current().generation());

        state.result(block("Techniksprint", 1));
        state.result(block("Techniksprint", 1));
        assertEquals(Set.of(1), store.current().release().results());
        assertEquals(2, store.current().generation(), "the same result releases only once");
    }
}
