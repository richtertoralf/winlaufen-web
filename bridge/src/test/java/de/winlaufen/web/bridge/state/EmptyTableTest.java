package de.winlaufen.web.bridge.state;

import de.winlaufen.web.bridge.source.winlaufen.ResultBlock;
import de.winlaufen.web.contract.CanonicalState;
import de.winlaufen.web.contract.PresentationConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An empty table with pointer -1 counts: the class has, as stated by the source, no rows yet.
 * Nobody finished, so there is neither a finish hint nor a new current finish. Observed with
 * WinLaufen 21.0 in a DSV sprint after "n" before the first finish of the class, and with
 * WinSpringen in a trial round.
 */
class EmptyTableTest {

    private static ResultBlock block(int classIndex, int pointer, List<List<String>> rows) {
        return new ResultBlock("Standardwettkampf", 1, new String[]{"Herren 21", "Damen 21"}, new int[]{0, 0},
                0, classIndex, 0, pointer, rows, List.of("Rang", "StNr", "Name", "Zeit"));
    }

    @Test
    void anEmptyTableIsTakenOverWithoutAFinish() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.result(block(1, 0, List.of(List.of("1", "11", "B", "0:03:20.0"))));
        long revision = store.get().sourceRevision();
        CanonicalState before = store.get().state();

        store.result(block(0, -1, List.of()));

        CanonicalState after = store.get().state();
        assertEquals(revision + 1, store.get().sourceRevision(), "the table is accepted");
        assertTrue(after.competition().classes().get(0).snapshot().rows().isEmpty(), "explicitly no rows");
        assertEquals(before.currentFinish(), after.currentFinish(), "no new current finish");
        assertEquals(before.finishHistory(), after.finishHistory(), "no finish hint");

        store.result(block(0, 0, List.of(List.of("1", "1", "A", "0:03:10.0"))));
        assertEquals(before.finishHistory().lastSequence() + 1,
                store.get().state().finishHistory().lastSequence(), "the first finish counts as usual");
    }
}
