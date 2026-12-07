package de.winlaufen.web.bridge;

import de.winlaufen.web.bridge.config.BridgeConfig;
import de.winlaufen.web.bridge.config.BridgeConfigStore;
import de.winlaufen.web.bridge.source.winlaufen.ResultBlock;
import de.winlaufen.web.bridge.startlist.StartListParser;
import de.winlaufen.web.bridge.startlist.StartListStore;
import de.winlaufen.web.bridge.state.CanonicalStateStore;
import de.winlaufen.web.contract.PresentationConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertNull;

class ReleaseLockOrderTest {

    @TempDir
    Path temp;

    @Test
    void anImportAndTheFirstResultOfAHeatDoNotDeadlock() throws Exception {
        Path file = temp.resolve("bridge.properties");
        Files.writeString(file, "source.host=127.0.0.1\noutputs.count=0\n");
        BridgeConfigStore configStore = new BridgeConfigStore(file);
        AtomicReference<BridgeConfig> config = new AtomicReference<>(configStore.load());
        CanonicalStateStore state = new CanonicalStateStore(PresentationConfig.defaults(), null);
        StartListStore startLists = StartListStore.besideConfig(file);

        CountDownLatch importHoldsStartList = new CountDownLatch(1);
        CountDownLatch resultHoldsState = new CountDownLatch(1);
        startLists.addListener(list -> {
            importHoldsStartList.countDown();
            try { resultHoldsState.await(2, TimeUnit.SECONDS); } catch (InterruptedException e) { }
        });
        startLists.addListener(BridgeMain.eventFollowsStartList(configStore, config, state));
        state.addListener(snapshot -> resultHoldsState.countDown());
        // Wired as in BridgeMain.main: the release runs on its own thread (#199).
        BridgeMain.releaseHeatsOnResults(state, startLists, BridgeMain.heatReleaseThread());

        Thread importer = new Thread(() -> {
            try {
                startLists.replace(StartListParser.parse(("StNr;Klasse;Startzeit Heat 1;Startzeit Heat 2\n"
                        + "1;Herren 21;17:40:00;18:00:00\n").getBytes(StandardCharsets.UTF_8), "ts.csv"));
            } catch (Exception e) { }
        }, "bridge-control");
        Thread winlaufen = new Thread(() -> {
            try { importHoldsStartList.await(2, TimeUnit.SECONDS); } catch (InterruptedException e) { }
            state.result(new ResultBlock("Techniksprint", 1, new String[]{"Herren 21"}, new int[]{0},
                    0, 0, 0, 0, List.of(List.of("1", "1", "0:03:10.0")), List.of("Rang", "StNr", "Gesamtzeit")));
        }, "winlaufen");
        importer.setDaemon(true);
        winlaufen.setDaemon(true);
        importer.start();
        winlaufen.start();
        importer.join(3000);
        winlaufen.join(3000);

        assertNull(ManagementFactory.getThreadMXBean().findDeadlockedThreads(),
                "import and first heat result block each other");
        for (int wait = 0; wait < 50 && startLists.current().release().results().isEmpty(); wait++) {
            Thread.sleep(50);
        }
        org.junit.jupiter.api.Assertions.assertEquals(java.util.Set.of(0),
                startLists.current().release().results(), "the result still releases its heat");
    }
}
