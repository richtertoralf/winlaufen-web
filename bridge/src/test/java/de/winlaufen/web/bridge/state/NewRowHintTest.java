package de.winlaufen.web.bridge.state;

import de.winlaufen.web.bridge.source.winlaufen.ResultBlock;
import de.winlaufen.web.contract.ContractJson;
import de.winlaufen.web.contract.FinishHint;
import de.winlaufen.web.contract.PresentationConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * #104: no finish is lost. A confirmed time can stay without a block of its own (observed once,
 * condition unknown), and a block in a connection gap is lost; a new row then shows up only in a
 * later table. Each such row gets a hint
 * marked {@code table_new}, before the unchanged pointer hint of the block.
 */
class NewRowHintTest {

    private static final List<String> HEADERS = List.of("Rang", "StNr", "Name, Vorname", "Laufzeit");

    @Test
    void twoConfirmationsInOneBlockGiveTwoHints() {
        CanonicalStateStore store = store();
        store.result(block(0, 0, 0, row("1", "4", "0:30:00.0")));
        // As observed once: StNr 9 and 6 arrive in one block; WinLaufen points to 6, the later one.
        store.result(block(0, 0, 2, row("1", "4", "0:30:00.0"), row("2", "9", "0:30:10.0"),
                row("3", "6", "0:30:12.0")));

        List<FinishHint> hints = store.get().state().finishHistory().hints();
        assertEquals(List.of("4", "9", "6"), hints.stream().map(hint -> hint.row().get(1)).toList());
        assertEquals(List.of(FinishHint.POINTER, FinishHint.TABLE_NEW, FinishHint.POINTER),
                hints.stream().map(FinishHint::origin).toList());
        assertEquals(hints.get(1).sourceRevision(), hints.get(2).sourceRevision(),
                "the hints of one block share its revision");
        assertEquals(List.of(1L, 2L, 3L), hints.stream().map(FinishHint::sequence).toList());
        assertEquals(1, hints.get(1).rowIndex());
        ContractJson.validateState(store.get().state(), PresentationConfig.defaults());
    }

    @Test
    void aRowMissedInAConnectionGapIsCaughtUpWithTheNextBlock() {
        CanonicalStateStore store = store();
        store.result(block(0, 0, 0, row("1", "4", "0:30:00.0")));
        // The block for StNr 7 was lost; the next block of the round brings 7 and 8.
        store.result(block(0, 0, 2, row("1", "4", "0:30:00.0"), row("2", "7", "0:30:05.0"),
                row("3", "8", "0:30:20.0")));
        assertEquals(List.of("4", "7", "8"), startNumbers(store));
    }

    @Test
    void aCorrectedTimeIsNotAFinish() {
        CanonicalStateStore store = store();
        store.result(block(0, 0, 1, row("1", "4", "0:30:00.0"), row("2", "9", "0:30:10.0")));
        store.result(block(0, 0, 0, row("1", "9", "0:29:50.0"), row("2", "4", "0:30:00.0")));
        assertEquals(List.of(FinishHint.POINTER, FinishHint.POINTER), origins(store),
                "known start numbers in a new order or with a new time give no extra hint");
    }

    @Test
    void aDeletedRowGivesNothing() {
        CanonicalStateStore store = store();
        store.result(block(0, 0, 1, row("1", "4", "0:30:00.0"), row("2", "9", "0:30:10.0")));
        store.result(block(0, 0, 0, row("1", "4", "0:30:00.0")));
        assertEquals(2, store.get().state().finishHistory().hints().size());
    }

    @Test
    void aCorrectedStartNumberAtThePointerGivesOnlyThePointer() {
        CanonicalStateStore store = store();
        store.result(block(0, 0, 0, row("1", "5", "0:30:00.0")));
        store.result(block(0, 0, 0, row("1", "50", "0:30:00.0")));
        assertEquals(List.of(FinishHint.POINTER, FinishHint.POINTER), origins(store));
    }

    @Test
    void theFirstTableOfARoundHasNothingToCompareWith() {
        CanonicalStateStore store = store();
        store.result(block(0, 0, 0, row("1", "4", "0:30:00.0")));
        // Round 1 starts with a block that already holds two rows: no previous table of round 1.
        store.result(block(0, 1, 1, row("1", "4", "0:45:00.0"), row("2", "9", "0:45:10.0")));
        assertEquals(List.of(FinishHint.POINTER, FinishHint.POINTER), origins(store));
    }

    @Test
    void anotherClassIsNotAPreviousTable() {
        CanonicalStateStore store = store();
        store.result(block(0, 0, 0, row("1", "4", "0:30:00.0")));
        store.result(block(1, 0, 1, row("1", "4", "0:31:00.0"), row("2", "12", "0:31:30.0")));
        assertEquals(List.of(FinishHint.POINTER, FinishHint.POINTER), origins(store));
    }

    @Test
    void withoutAUsableStartNumberNothingIsDerived() {
        CanonicalStateStore store = store();
        store.result(block(0, 0, 0, row("1", "4", "0:30:00.0")));
        store.result(block(0, 0, 2, row("1", "4", "0:30:00.0"), row("2", "", "0:30:10.0"),
                row("3", "6", "0:30:12.0")));
        assertEquals(List.of(FinishHint.POINTER, FinishHint.POINTER), origins(store), "empty start number");

        CanonicalStateStore twice = store();
        twice.result(block(0, 0, 0, row("1", "4", "0:30:00.0")));
        twice.result(block(0, 0, 2, row("1", "4", "0:30:00.0"), row("2", "6", "0:30:10.0"),
                row("3", "6", "0:30:12.0")));
        assertEquals(List.of(FinishHint.POINTER, FinishHint.POINTER), origins(twice), "start number twice");

        CanonicalStateStore noColumn = store();
        List<String> headers = List.of("Rang", "Name, Vorname", "Laufzeit");
        noColumn.result(new ResultBlock("Standardwettkampf", 1, new String[]{"Herren", "Damen"},
                new int[]{0, 0}, 0, 0, 0, 0, List.of(List.of("1", "A", "0:30:00.0")), headers));
        noColumn.result(new ResultBlock("Standardwettkampf", 1, new String[]{"Herren", "Damen"},
                new int[]{0, 0}, 0, 0, 0, 1,
                List.of(List.of("1", "A", "0:30:00.0"), List.of("2", "B", "0:30:10.0"),
                        List.of("3", "C", "0:30:12.0")), headers));
        assertEquals(List.of(FinishHint.POINTER, FinishHint.POINTER), origins(noColumn), "no StNr column");
    }

    @Test
    void anOlderHintWithoutOriginStaysReadable() {
        FinishHint older = new FinishHint(1, 1, 0, "Herren", 0, HEADERS, List.of("1", "4", "A", "0:30:00.0"), 0);
        assertNull(older.origin(), "a bridge before #104 sends no origin");
    }

    private static CanonicalStateStore store() {
        return new CanonicalStateStore(PresentationConfig.defaults(), null);
    }

    private static ResultBlock block(int classIndex, int round, int pointer, List<String>... rows) {
        return new ResultBlock("Standardwettkampf", 1, new String[]{"Herren", "Damen"}, new int[]{1, 1}, 0,
                classIndex, round, pointer, List.of(rows), HEADERS);
    }

    private static List<String> row(String rank, String startNumber, String time) {
        return List.of(rank, startNumber, "Name " + startNumber, time);
    }

    private static List<String> origins(CanonicalStateStore store) {
        return store.get().state().finishHistory().hints().stream().map(FinishHint::origin).toList();
    }

    private static List<String> startNumbers(CanonicalStateStore store) {
        return store.get().state().finishHistory().hints().stream().map(hint -> hint.row().get(1)).toList();
    }
}
