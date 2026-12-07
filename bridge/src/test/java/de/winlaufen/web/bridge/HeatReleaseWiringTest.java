package de.winlaufen.web.bridge;

import de.winlaufen.web.bridge.startlist.StartListParser;
import de.winlaufen.web.bridge.startlist.StartListStore;
import de.winlaufen.web.bridge.state.CanonicalSnapshot;
import de.winlaufen.web.contract.CanonicalState;
import de.winlaufen.web.contract.ClassSnapshot;
import de.winlaufen.web.contract.Competition;
import de.winlaufen.web.contract.CompetitionClass;
import de.winlaufen.web.contract.PresentationConfig;
import de.winlaufen.web.contract.SourceHealth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * #199: a result table of a heat releases that heat in the stored start list, as the bridge wires
 * it to every new competition state. Results of another competition type release nothing.
 */
class HeatReleaseWiringTest {

    @TempDir
    Path temp;

    private static CanonicalSnapshot snapshot(String type, int heat) {
        ClassSnapshot table = new ClassSnapshot(7, List.of("Rang", "StNr", "Gesamtzeit"),
                List.of(List.of("1", "1", "0:03:10.0")), heat);
        Competition competition = new Competition(type, 0, 1, 0, heat,
                List.of(new CompetitionClass(0, "Herren 21", 0, table, List.of(table))));
        return new CanonicalSnapshot(7, new CanonicalState(SourceHealth.CONNECTED, null, competition,
                null, null), PresentationConfig.defaults());
    }

    @Test
    void aHeatWithResultsIsReleasedOnceAndOnlyForACompetitionWithHeats() throws Exception {
        StartListStore store = StartListStore.open(temp.resolve("startlist.properties"));
        store.replace(StartListParser.parse(("StNr;Klasse;Startzeit Heat 1;Startzeit Heat 2\n"
                + "1;Herren 21;17:40:00;18:00:00\n").getBytes(StandardCharsets.UTF_8), "ts.csv"));

        BridgeMain.releaseHeatsByResults(store, snapshot("Standardwettkampf", 1));
        assertEquals(Set.of(), store.current().release().results());
        assertEquals(1, store.current().generation());

        BridgeMain.releaseHeatsByResults(store, snapshot("Techniksprint", 1));
        BridgeMain.releaseHeatsByResults(store, snapshot("Techniksprint", 1));
        assertEquals(Set.of(1), store.current().release().results());
        assertEquals(2, store.current().generation(), "the same result releases only once");
    }
}
