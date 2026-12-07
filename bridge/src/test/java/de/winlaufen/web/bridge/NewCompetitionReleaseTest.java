package de.winlaufen.web.bridge;

import de.winlaufen.web.bridge.config.BridgeConfig;
import de.winlaufen.web.bridge.config.BridgeConfigStore;
import de.winlaufen.web.bridge.output.OutputTargetManager;
import de.winlaufen.web.bridge.source.winlaufen.ResultBlock;
import de.winlaufen.web.bridge.startlist.StartListParser;
import de.winlaufen.web.bridge.startlist.StartListStore;
import de.winlaufen.web.bridge.state.CanonicalStateStore;
import de.winlaufen.web.contract.PresentationConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NewCompetitionReleaseTest {

    @TempDir
    Path temp;

    private static byte[] csv(String times) {
        return ("StNr;Klasse;Startzeit Heat 1;Startzeit Heat 2\n1;Herren 21;" + times + "\n")
                .getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void neuerWettkampfStartsWithoutReleaseWhileTheOldResultsAreStillInTheState() throws Exception {
        Path file = temp.resolve("bridge.properties");
        Files.writeString(file, "source.host=127.0.0.1\noutputs.count=0\n");
        BridgeConfigStore configStore = new BridgeConfigStore(file);
        AtomicReference<BridgeConfig> config = new AtomicReference<>(configStore.load());
        CanonicalStateStore state = new CanonicalStateStore(PresentationConfig.defaults(), null);
        StartListStore startLists = StartListStore.besideConfig(file);
        var publishEvent = BridgeMain.eventFollowsStartList(configStore, config, state);
        startLists.addListener(publishEvent);
        state.addListener(snapshot -> BridgeMain.releaseHeatsByResults(startLists, snapshot));

        startLists.replace(StartListParser.parse(csv("17:40:00;18:00:00"), "ts1.csv"));
        for (int heat = 0; heat < 2; heat++) {
            state.result(new ResultBlock("Techniksprint", 1, new String[]{"Herren 21"}, new int[]{0},
                    0, 0, heat, 0, List.of(List.of("1", "1", "0:03:10.0")),
                    List.of("Rang", "StNr", "Gesamtzeit")));
        }
        assertEquals(Set.of(0, 1), startLists.current().release().results());

        var parsed = StartListParser.parse(csv("10:00:00;10:30:00"), "ts2.csv");
        BridgeMain.newCompetition(new OutputTargetManager(List.of(), "s", state, startLists),
                startLists, state, parsed, () -> {
                    BridgeMain.dropOperatorEvent(configStore, config);
                    publishEvent.accept(startLists.current());
                });

        assertEquals(Set.of(), startLists.current().release().released());
    }
}
