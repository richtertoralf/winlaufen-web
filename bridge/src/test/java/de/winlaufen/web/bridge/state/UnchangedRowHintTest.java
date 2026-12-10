package de.winlaufen.web.bridge.state;

import de.winlaufen.web.bridge.source.winlaufen.ResultBlock;
import de.winlaufen.web.contract.FinishHint;
import de.winlaufen.web.contract.PresentationConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * #225: a pointer to a row that is unchanged against the previous table of the same class and
 * round, and whose start number already had a hint there, is no new finish. WinLaufen sends such a
 * block after "d", WinSpringen when a row is confirmed again. The current finish still follows the
 * source.
 */
class UnchangedRowHintTest {

    private static final List<String> HEADERS = List.of("Rang", "StNr", "Name, Vorname", "Total");

    @Test
    void anUnchangedRepeatGivesNoHintButMovesTheCurrentFinish() {
        CanonicalStateStore store = store();
        store.result(block(0, 0, 0, row("1", "4", "90.0")));
        store.result(block(0, 0, 1, row("1", "4", "90.0"), row("2", "9", "85.5")));
        store.result(block(0, 0, 0, row("1", "4", "90.0"), row("2", "9", "85.5")));
        assertEquals(List.of("4", "9"), startNumbers(store));
        assertEquals(0, store.get().state().currentFinish().rowIndex());
        assertEquals(store.get().sourceRevision(), store.get().state().currentFinish().snapshotSourceRevision());
    }

    @Test
    void anotherRankAloneIsNoChange() {
        CanonicalStateStore store = store();
        store.result(block(0, 1, 0, row("1", "4", "180.0"), row("2", "9", "170.0")));
        // A correction elsewhere moves StNr 4 to rank 2; confirming its row again is no new jump.
        store.result(block(0, 1, 1, row("1", "9", "185.0"), row("2", "4", "180.0")));
        assertEquals(List.of("4"), startNumbers(store));
    }

    @Test
    void aNewValueInTheRowIsANewFinish() {
        CanonicalStateStore store = store();
        store.result(block(0, 1, 0, row("1", "4", "90.0")));
        store.result(block(0, 1, 0, row("1", "4", "180.0")));
        assertEquals(List.of("4", "4"), startNumbers(store));
    }

    @Test
    void aKnownRowWithoutAnEarlierHintGetsOne() {
        CanonicalStateStore store = store();
        // The first table already holds StNr 13 next to 12, the pointer names 12; the block for 13
        // comes next with the same table (observed with WinLaufen, device clock before block).
        store.result(block(0, 0, 1, row("1", "13", "2:12:32.8"), row("2", "12", "2:12:41.8")));
        store.result(block(0, 0, 0, row("1", "13", "2:12:32.8"), row("2", "12", "2:12:41.8")));
        assertEquals(List.of("12", "13"), startNumbers(store));
    }

    @Test
    void anotherRoundIsNoRepeat() {
        CanonicalStateStore store = store();
        store.result(block(0, 0, 0, row("1", "4", "90.0")));
        store.result(block(0, 1, 0, row("1", "4", "90.0")));
        assertEquals(List.of(FinishHint.POINTER, FinishHint.POINTER),
                store.get().state().finishHistory().hints().stream().map(FinishHint::origin).toList());
    }

    private static CanonicalStateStore store() {
        return new CanonicalStateStore(PresentationConfig.defaults(), null);
    }

    @SafeVarargs
    private static ResultBlock block(int classIndex, int round, int pointer, List<String>... rows) {
        return new ResultBlock("Sprungwettkampf", 0, new String[] {"Schüler S14 m"}, new int[] {2}, 0,
                classIndex, round, pointer, List.of(rows), HEADERS);
    }

    private static List<String> row(String rank, String startNumber, String total) {
        return List.of(rank, startNumber, "Muster, Max", total);
    }

    private static List<String> startNumbers(CanonicalStateStore store) {
        return store.get().state().finishHistory().hints().stream().map(hint -> hint.row().get(1)).toList();
    }
}
