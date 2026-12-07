package de.winlaufen.web.bridge.state;

import de.winlaufen.web.bridge.source.winlaufen.ResultBlock;
import de.winlaufen.web.contract.CanonicalState;
import de.winlaufen.web.contract.PresentationConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * #222: WinSpringen sent, after "n" in the second round, the table of class S14 under the index of
 * class S15. Such a table is dropped; the next, correct table of S15 is taken over as usual.
 */
class TableOfAnotherClassTest {

    private static ResultBlock block(int classIndex, int round, int pointer, List<List<String>> rows) {
        return new ResultBlock("Sprungwettkampf", 1, new String[]{"Schüler S14 m", "Schüler S15 m"},
                new int[]{1, 1}, 0, classIndex, round, pointer, rows, List.of("Rang", "StNr", "Name", "Total"));
    }

    private static List<String> row(String rank, String bib, String total) {
        return List.of(rank, bib, "Springer " + bib, total);
    }

    @Test
    void theTableOfAnotherClassIsDropped() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.result(block(0, 0, 0, List.of(row("1", "1", "110.0"), row("2", "2", "100.0"))));
        store.result(block(1, 0, 0, List.of(row("1", "7", "120.0"), row("2", "8", "115.0"), row("3", "9", "90.0"))));
        List<List<String>> s14second = List.of(row("1", "1", "225.0"), row("2", "2", "205.0"));
        store.result(block(0, 1, 1, s14second));
        CanonicalState before = store.get().state();

        store.result(block(1, 1, 0, s14second));

        assertEquals(before, store.get().state(), "nothing changes, no finish hint");
        assertEquals(before.competition().classes().get(1).rounds(),
                store.get().state().competition().classes().get(1).rounds());

        store.result(block(1, 1, 1, List.of(row("1", "7", "240.0"), row("2", "8", "230.0"))));
        CanonicalState after = store.get().state();
        assertEquals(1, after.competition().classes().get(1).snapshot().roundOrHeat());
        assertEquals("8", after.competition().classes().get(1).snapshot().rows().get(1).get(1));
        assertEquals(before.finishHistory().lastSequence() + 1, after.finishHistory().lastSequence(),
                "only the pointer hint of the real jump");
    }

    @Test
    void theFirstTableOfAClassIsNeverDropped() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.result(block(0, 0, 0, List.of(row("1", "1", "110.0"))));

        store.result(block(1, 0, 0, List.of(row("1", "1", "110.0"))));

        assertEquals(1, store.get().state().competition().classes().get(1).snapshot().rows().size(),
                "without earlier tables of the class nothing can be told apart");
    }
}
