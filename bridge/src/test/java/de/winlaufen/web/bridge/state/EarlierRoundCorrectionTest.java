package de.winlaufen.web.bridge.state;

import de.winlaufen.web.bridge.source.winlaufen.ResultBlock;
import de.winlaufen.web.contract.CanonicalState;
import de.winlaufen.web.contract.PresentationConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * #206: a correction in an earlier heat while a later one runs replaces only that heat's table.
 * LIVE stays on the running heat, and the correction is no new finish.
 */
class EarlierRoundCorrectionTest {

    private static ResultBlock block(int heat, int pointer, List<List<String>> rows) {
        return new ResultBlock("Techniksprint", 1, new String[]{"Herren 21"}, new int[]{0}, 0, 0, heat, pointer,
                rows, List.of("Rang", "StNr", "Name", "Zeit"));
    }

    private static final List<String> A = List.of("1", "1", "A", "0:03:10.0");
    private static final List<String> B = List.of("2", "2", "B", "0:03:20.0");

    @Test
    void aCorrectionOfHeatOneKeepsLiveOnHeatTwo() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.result(block(0, 1, List.of(A, B)));
        store.result(block(1, 0, List.of(List.of("1", "2", "B", "0:03:05.0"))));
        CanonicalState before = store.get().state();

        store.result(block(0, 1, List.of(A, List.of("2", "2", "B", "0:03:25.0"))));
        CanonicalState after = store.get().state();

        assertEquals(1, after.competition().roundOrHeat(), "the competition stays on heat 2");
        assertEquals(1, after.competition().classes().get(0).snapshot().roundOrHeat(), "LIVE shows heat 2");
        assertEquals(before.currentFinish(), after.currentFinish(), "no new current finish");
        assertEquals(before.finishHistory(), after.finishHistory(), "a correction is no new finish");
        assertEquals("0:03:25.0", after.competition().classes().get(0).rounds().get(0).rows().get(1).get(3),
                "the corrected time is in the table of heat 1");
        assertEquals(before.competition().classes().get(0).snapshot(), after.competition().classes().get(0).rounds().get(1));
    }

    @Test
    void aNewRunnerInAnEarlierRoundStillSwitches() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.result(block(0, 0, List.of(A)));
        store.result(block(1, 0, List.of(List.of("1", "1", "A", "0:06:30.0"))));

        store.result(block(0, 1, List.of(A, B)));

        CanonicalState after = store.get().state();
        assertEquals(0, after.competition().roundOrHeat(), "a new finish in round 1 is reported as before");
        assertEquals(1, after.currentFinish().rowIndex());
    }

    @Test
    void aBlockOfTheRunningRoundIsHandledAsBefore() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.result(block(0, 1, List.of(A, B)));
        long hints = store.get().state().finishHistory().lastSequence();

        store.result(block(0, 1, List.of(A, List.of("2", "2", "B", "0:03:25.0"))));

        assertEquals(hints + 1, store.get().state().finishHistory().lastSequence(), "unchanged behaviour");
    }
}
