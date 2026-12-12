package de.winlaufen.web.bridge.state;

import de.winlaufen.web.bridge.source.winlaufen.ClockValue;
import de.winlaufen.web.bridge.source.winlaufen.ResultBlock;
import de.winlaufen.web.bridge.source.winlaufen.WinLaufenProtocolReader;
import de.winlaufen.web.contract.ClassSnapshot;
import de.winlaufen.web.contract.CompetitionClass;
import de.winlaufen.web.contract.ContractJson;
import de.winlaufen.web.contract.FinishHint;
import de.winlaufen.web.contract.PresentationConfig;
import org.junit.jupiter.api.Test;

import java.io.EOFException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Original WinLaufen 20 streams from the reference environment, read by the production reader
 * and adopted by the production store. They pin what WinLaufen delivers and how Sprecher-Web
 * holds it: the latest table of every class and the table of every class and round.
 */
class ReferenceRecordingTest {

    private static final List<String> RUNNING_HEADERS =
            List.of("Rang", "StNr", "Name, Vorname", "Verein", "Vbd", "Laufzeit", "Rückstand");

    @Test
    void relayDeliversOneBlockPerTimingWithTheZeroBasedPositionOfTheTiming() throws Exception {
        List<ResultBlock> blocks = read("/protocol/relay/server-stream.bin");

        assertEquals(241, blocks.size());
        ResultBlock first = blocks.get(0);
        assertEquals("Standardwettkampf", first.competitionType());
        assertEquals(1, first.evaluationMode());
        assertArrayEquals(new String[]{"Männer"}, first.classNames());
        assertArrayEquals(new int[]{11}, first.roundsOrTeamSize(), "timings minus one, not team size");
        assertEquals(List.of("Rang", "StNr", "Staffel", "Vbd", "Gesamtzeit", "Rückstand", "Name, Vorname"),
                first.headers());
        Map<Integer, Integer> perRound = new HashMap<>();
        blocks.forEach(block -> perRound.merge(block.roundOrHeat(), 1, Integer::sum));
        for (int round = 0; round <= 11; round++) {
            assertEquals(round == 0 ? 21 : 20, perRound.get(round), "round " + round);
        }

        CanonicalStateStore store = replay(blocks);
        CompetitionClass men = store.get().state().competition().classes().get(0);
        assertEquals(11, men.snapshot().roundOrHeat(), "the last table is the table of the last timing");
        assertEquals(20, men.snapshot().rows().size());
        assertEquals(12, men.rounds().size(), "one table per timing");
    }

    @Test
    void roundsOfAStandardCompetitionAlternateAndEachRoundKeepsItsOwnTable() throws Exception {
        List<ResultBlock> race = new ArrayList<>(read("/protocol/multiple-timings/connection-1.bin"));
        race.addAll(read("/protocol/multiple-timings/connection-2.bin"));
        List<ResultBlock> additions = read("/protocol/multiple-timings/connection-3.bin");

        ResultBlock first = race.get(0);
        assertArrayEquals(new String[]{"Herren 21", "Damen 21"}, first.classNames());
        assertArrayEquals(new int[]{2, 1}, first.roundsOrTeamSize(), "per class: timings minus one");
        assertEquals(RUNNING_HEADERS, first.headers(), "same header in every round");
        assertTrue(fallsBackToAnEarlierRound(race), "a block may belong to an earlier round than its predecessor");

        CanonicalStateStore store = replay(race);
        List<CompetitionClass> classes = store.get().state().competition().classes();
        assertEquals(2, classes.get(0).snapshot().roundOrHeat());
        assertEquals(8, classes.get(0).snapshot().rows().size());
        assertEquals(1, classes.get(1).snapshot().roundOrHeat());
        assertEquals(10, classes.get(1).snapshot().rows().size());

        // A later addition in an earlier round becomes the latest table, but the table of the
        // last timing stays in its round.
        additions.forEach(store::result);
        CompetitionClass men = store.get().state().competition().classes().get(0);
        assertEquals(1, men.snapshot().roundOrHeat());
        assertEquals(9, men.snapshot().rows().size());
        assertEquals(List.of(0, 1, 2), men.rounds().stream().map(ClassSnapshot::roundOrHeat).toList());
        assertEquals(8, men.rounds().get(2).rows().size());
        assertEquals(List.of(0, 1), store.get().state().competition().classes().get(1).rounds().stream()
                .map(ClassSnapshot::roundOrHeat).toList());
        assertEquals(50, store.get().state().finishHistory().hints().size(), "every block is a hint");
    }

    @Test
    void switchingTheEvaluationModeReplacesTheClassListWithoutCarryingTablesOver() throws Exception {
        List<ResultBlock> blocks = read("/protocol/evaluation-modes/server-stream.bin");

        assertEquals(20, blocks.size());
        List<Integer> modes = blocks.stream().map(ResultBlock::evaluationMode).toList();
        assertEquals(List.of(1, 1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 2, 2, 0, 0, 0, 0, 0, 0), modes);
        assertArrayEquals(new String[]{"Herren 21", "Damen 21", "Herren 31", "Damen 31"}, blocks.get(0).classNames());
        assertArrayEquals(new String[]{"Männer", "Frauen"}, blocks.get(7).classNames());
        assertArrayEquals(new String[]{"Alle Klassen"}, blocks.get(14).classNames());
        blocks.forEach(block -> assertEquals(0, block.roundOrHeat()));
        blocks.forEach(block -> assertEquals(RUNNING_HEADERS, block.headers()));

        CanonicalStateStore store = replay(blocks.subList(0, 8));
        List<CompetitionClass> categories = store.get().state().competition().classes();
        assertEquals(2, categories.size());
        assertNull(categories.get(0).snapshot(), "no table of the previous mode is carried over");
        assertTrue(categories.get(0).rounds().isEmpty());
        assertEquals(8, categories.get(1).snapshot().rows().size(), "includes finishes before the switch");

        blocks.subList(8, blocks.size()).forEach(store::result);
        List<CompetitionClass> all = store.get().state().competition().classes();
        assertEquals(1, all.size());
        assertEquals(20, all.get(0).snapshot().rows().size());
        // #254: both switches happen within one competition, so no finish hint is lost.
        assertEquals(20, store.get().state().finishHistory().hints().size(), "every block is a hint");
    }

    /**
     * #254: within one competition, WinLaufen 21.0 adds a class for a late entry, drops it again,
     * renames a class and changes the competition type; each arrives with the next time. None of
     * it is a competition change, so every block keeps its hint.
     */
    @Test
    void classListAndCompetitionTypeChangeWithinOneCompetitionKeepEveryHint() throws Exception {
        List<ResultBlock> blocks = read("/protocol/class-list-changes/server-stream.bin");

        assertEquals(8, blocks.size());
        String[] four = {"Herren 21", "Damen 21", "Herren 31", "Damen 31"};
        assertArrayEquals(four, blocks.get(0).classNames());
        assertArrayEquals(new String[]{"Herren 21", "Damen 21", "Herren 31", "Damen 31", "Herren 36"},
                blocks.get(3).classNames(), "late entry into an empty class");
        assertArrayEquals(four, blocks.get(5).classNames(), "the class is empty again");
        assertArrayEquals(new String[]{"Herren 21", "Damen 21", "Herren 31", "Damen 31 Elite"},
                blocks.get(6).classNames(), "renamed class");
        assertEquals("Standardwettkampf", blocks.get(6).competitionType());
        assertEquals("DSV-Sprint", blocks.get(7).competitionType());
        assertArrayEquals(blocks.get(6).classNames(), blocks.get(7).classNames());

        CanonicalStateStore store = replay(blocks);
        var history = store.get().state().finishHistory();
        assertEquals(8, history.lastSequence());
        assertEquals(8, history.hints().size(), "every block is a hint, none is discarded");
    }

    @Test
    void pursuitIsTheSecondRaceOfASeriesWithTotalTimeAndGapToTheLeader() throws Exception {
        List<ResultBlock> blocks = read("/protocol/pursuit/server-stream.bin");

        assertEquals(9, blocks.size(), "nine finishes; the runner who did not start sends nothing");
        for (int i = 0; i < blocks.size(); i++) {
            ResultBlock block = blocks.get(i);
            assertEquals("Kombination 2. Rennen", block.competitionType());
            assertEquals(1, block.evaluationMode());
            assertArrayEquals(new String[]{"Herren 21"}, block.classNames());
            assertArrayEquals(new int[]{0}, block.roundsOrTeamSize());
            assertEquals(0, block.roundOrHeat());
            assertEquals(List.of("Rang", "StNr", "Name, Vorname", "Verein", "Vbd", "Gesamtzeit", "Rückstand"),
                    block.headers(), "Gesamtzeit instead of Laufzeit");
            assertEquals(i + 1, block.rows().size());
        }

        CanonicalStateStore store = replay(blocks);
        CompetitionClass men = store.get().state().competition().classes().get(0);
        List<List<String>> rows = men.snapshot().rows();
        assertEquals(List.of("1", "2", "ECKHARDT Felix", "SC Beispieltal", "TSV", "0:25:50.8", "0:00:00.0"), rows.get(0));
        assertEquals(List.of("2", "4", "HOLLSTEIN Tobias", "SC Beispieltal", "TSV", "0:26:05.6", "0:00:14.8"), rows.get(1));
        assertTrue(rows.stream().noneMatch(row -> row.get(1).equals("8")), "the runner who did not start has no row");
        assertEquals(9, store.get().state().finishHistory().hints().size());
    }

    @Test
    void biathlonIndividualKeepsEveryTimingWhenTwoArriveInOneBlockAfterAReconnect() throws Exception {
        List<String> rejected = new ArrayList<>();
        List<ResultBlock> race = new ArrayList<>(read("/protocol/biathlon-individual/connection-1.bin", rejected));
        assertEquals(6, race.size());
        assertEquals(1, rejected.size(), "connection 1 ends with block data, which is skipped (#108)");
        assertTrue(rejected.get(0).contains("14 bytes"), rejected.get(0));
        race.addAll(read("/protocol/biathlon-individual/connection-2.bin", rejected));
        assertEquals(1, rejected.size(), "connection 2 has no rejected object");
        assertEquals(54, race.size(), "55 timings, two of them in one block");

        ResultBlock first = race.get(0);
        assertEquals("Standardwettkampf", first.competitionType());
        assertEquals(1, first.evaluationMode());
        assertArrayEquals(new String[]{"Männer"}, first.classNames());
        assertArrayEquals(new int[]{2}, first.roundsOrTeamSize(), "three timings");
        assertEquals(List.of("Rang", "StNr", "Name, Vorname", "Verein", "Vbd", "Schießen", "Gesamtzeit", "Rückstand"),
                first.headers());
        ResultBlock twoTimings = race.get(6);
        assertEquals(0, twoTimings.roundOrHeat());
        assertEquals(6, race.get(5).rows().size());
        assertEquals(8, twoTimings.rows().size(), "bibs 9 and 6 arrive in one block");
        assertEquals("6", twoTimings.rows().get(twoTimings.currentFinishIndex()).get(1),
                "the block points at the time confirmed last");

        CanonicalStateStore store = replay(race);
        List<FinishHint> hints = store.get().state().finishHistory().hints();
        assertEquals(55, hints.size(), "one hint per timing");
        List<FinishHint> derived = hints.stream().filter(hint -> FinishHint.TABLE_NEW.equals(hint.origin())).toList();
        assertEquals(1, derived.size(), "all other hints come from the pointer");
        FinishHint bib9 = derived.get(0);
        FinishHint bib6 = hints.get(hints.indexOf(bib9) + 1);
        assertEquals("9", startNumber(bib9));
        assertEquals(0, bib9.roundOrHeat());
        assertEquals(FinishHint.POINTER, bib6.origin());
        assertEquals("6", startNumber(bib6));
        assertEquals(bib6.sourceRevision(), bib9.sourceRevision(), "both hints come from the same block");

        // Bib 12 did not start; bib 17 gave up after its first timing.
        List<String> started = IntStream.rangeClosed(1, 20).filter(bib -> bib != 12).mapToObj(String::valueOf).toList();
        List<String> finishers = started.stream().filter(bib -> !bib.equals("17")).toList();
        Map<Integer, List<String>> perRound = new TreeMap<>();
        hints.forEach(hint -> perRound.computeIfAbsent(hint.roundOrHeat(), round -> new ArrayList<>()).add(startNumber(hint)));
        assertEquals(List.of(0, 1, 2), List.copyOf(perRound.keySet()));
        assertEquals(started, sortedByNumber(perRound.get(0)), "round 0: every runner who started, once");
        assertEquals(finishers, sortedByNumber(perRound.get(1)));
        assertEquals(finishers, sortedByNumber(perRound.get(2)));

        CompetitionClass men = store.get().state().competition().classes().get(0);
        assertEquals(2, men.snapshot().roundOrHeat());
        assertEquals(List.of(19, 18, 18), men.rounds().stream().map(round -> round.rows().size()).toList());
        ContractJson.validateState(store.get().state(), PresentationConfig.defaults());
    }

    /** #115: WinLaufen 21.0 without „PC-Zeit einblenden“ and without a timing device clock. */
    @Test
    void withoutPcTimeWinLaufenSendsResultBlocksButNoClockTelegram() throws Exception {
        List<ClockValue> clocks = new ArrayList<>();
        List<ResultBlock> blocks = new ArrayList<>();
        try (InputStream source = ReferenceRecordingTest.class.getResourceAsStream("/protocol/biathlon-no-clock/connection-1.bin");
             ObjectInputStream input = new ObjectInputStream(source)) {
            WinLaufenProtocolReader reader = new WinLaufenProtocolReader(input, clocks::add, blocks::add);
            while (true) {
                try {
                    reader.readNext();
                } catch (EOFException done) {
                    break;
                }
            }
        }
        assertEquals(List.of(), clocks, "not a single clock telegram in about three minutes");
        assertEquals(13, blocks.size(), "14 timings and a correction, two timings in one block");
        assertEquals(List.of("Rang", "StNr", "Name, Vorname", "Verein", "Vbd", "Schießen", "Gesamtzeit", "Rückstand"),
                blocks.get(0).headers());

        CanonicalStateStore store = replay(blocks);
        List<FinishHint> hints = store.get().state().finishHistory().hints();
        assertEquals(14, hints.size());
        List<FinishHint> derived = hints.stream().filter(hint -> FinishHint.TABLE_NEW.equals(hint.origin())).toList();
        assertEquals(1, derived.size());
        assertEquals("4", startNumber(derived.get(0)), "bib 4 got no block of its own");
        CompetitionClass men = store.get().state().competition().classes().get(0);
        assertEquals(List.of(9, 4), men.rounds().stream().map(round -> round.rows().size()).toList());
        assertTrue(men.rounds().get(0).rows().stream().noneMatch(row -> row.get(1).equals("11")),
                "the correction 11 → 9 replaces the row");
        assertNull(store.get().state().clock(), "no competition time is made up");
        ContractJson.validateState(store.get().state(), PresentationConfig.defaults());
    }

    /**
     * #118: with the clock source „Uhrzeit vom Zeitmessgerät einblenden“ and a timing device that
     * sends time-of-day lines, WinLaufen sends short clock telegrams (`Uhr15:41:1`). In
     * `device-clock-before-block` every result block follows one within 18–49 ms. Each short clock is
     * rejected on its own and every block arrives; before #119 two of the five were lost.
     */
    @Test
    void shortDeviceClocksAreRejectedOnTheirOwnAndEveryResultBlockArrives() throws Exception {
        List<String> rejected = new ArrayList<>();
        assertEquals(List.of(), read("/protocol/device-clock-short/connection-1.bin", rejected),
                "short clocks alone are no result blocks");
        assertEquals(13, rejected.size());
        assertTrue(rejected.stream().allMatch(reason -> reason.startsWith("Unrecognized clock telegram")), rejected.toString());

        rejected.clear();
        List<ClockValue> clocks = new ArrayList<>();
        List<ResultBlock> blocks = new ArrayList<>();
        try (InputStream source = ReferenceRecordingTest.class.getResourceAsStream("/protocol/device-clock-before-block/connection-1.bin");
             ObjectInputStream input = new ObjectInputStream(source)) {
            WinLaufenProtocolReader reader = new WinLaufenProtocolReader(input, clocks::add, blocks::add);
            while (true) {
                try {
                    reader.readNext();
                } catch (WinLaufenProtocolReader.ProtocolException skipped) {
                    rejected.add(skipped.getMessage());
                } catch (EOFException done) {
                    break;
                }
            }
        }
        assertEquals(List.of("12", "13", "14", "15", "16"), blocks.stream()
                .map(block -> block.rows().get(block.currentFinishIndex()).get(1)).toList(), "every block arrives");
        assertEquals(43, rejected.size(), "each short clock is rejected on its own");
        assertTrue(rejected.stream().allMatch(reason -> reason.startsWith("Unrecognized clock telegram")), rejected.toString());
        assertEquals(List.of(), clocks, "the short form is not shown as competition time");

        CanonicalStateStore store = replay(blocks);
        assertEquals(5, store.get().state().finishHistory().hints().size());
        assertNull(store.get().state().clock());
        ContractJson.validateState(store.get().state(), PresentationConfig.defaults());
    }

    /** The classes of the DSV-Sprint mit FF used in both WinLaufen recordings of #222. */
    private static final Map<String, List<String>> DSV_SPRINT_CLASSES = Map.of(
            "Herren 21", numbers(1, 2), "Damen 21", numbers(3, 4),
            "Herren 31", numbers(5, 10), "Damen 31", numbers(11, 16));

    /**
     * #222, WinLaufen, DSV-Sprint mit FF: after a correction in Herren 31, "d" in Damen 31 sent
     * the rows of Herren 31 under the index of Damen 31 (block 18 of 34). The block is dropped.
     */
    @Test
    void theTableOfAnotherClassAfterADisqualificationIsDropped() throws Exception {
        List<ResultBlock> blocks = read("/protocol/wrong-class/winlaufen-dsv-sprint-ff.bin");
        assertEquals(34, blocks.size());
        assertEquals(3, blocks.get(17).classIndex(), "addressed to Damen 31");
        assertEquals(blocks.get(16).rows(), blocks.get(17).rows(), "with the rows of the Herren 31 table just before");

        assertEquals(List.of("16", "12", "15", "13", "11"), startNumbers(replay(blocks.subList(0, 18)), 3),
                "Damen 31 keeps its table");
        CanonicalStateStore store = replay(blocks);
        assertEveryHintNamesARunnerOfItsClass(store, DSV_SPRINT_CLASSES);
        assertEquals(31, store.get().state().finishHistory().hints().size(),
                "one per block, none for the empty first block, the dropped one and the unchanged repeat of block 13 (#225)");
    }

    /**
     * #222, WinLaufen 21.0 with the original Sprecher-PC connected: "n" in Herren 21 sent the rows of
     * Damen 31, a later "d" in Damen 31 those of Herren 31. Both blocks are dropped; the original
     * Sprecher-PC showed them under the addressed class, Herren 21 until the end.
     */
    @Test
    void tablesOfAnotherClassAfterNotStartedAndDisqualifiedAreDropped() throws Exception {
        List<ResultBlock> blocks = read("/protocol/wrong-class/winlaufen-n-and-d.bin");
        assertEquals(16, blocks.size());

        CanonicalStateStore store = replay(blocks);
        assertEquals(List.of("1"), startNumbers(store, 0), "Herren 21 keeps its own table to the end");
        assertEquals(List.of("16", "15", "13", "11"), startNumbers(store, 3));
        assertEveryHintNamesARunnerOfItsClass(store, DSV_SPRINT_CLASSES);
        assertEquals(12, store.get().state().finishHistory().hints().size(),
                "one per block, none for the two dropped and none for the two unchanged repeats after \"d\" (#225)");
    }

    /**
     * #222, WinSpringen/NK demo with the original Sprecher-PC connected: "n" in the second round of
     * S15 and a later "d" for a second-round jump in S15 each sent the S14 table under S15.
     */
    @Test
    void tablesOfAnotherClassFromWinSpringenAreDropped() throws Exception {
        List<ResultBlock> blocks = read("/protocol/wrong-class/winspringen-n-and-d.bin");
        assertEquals(11, blocks.size());
        assertEquals("Sprungwettkampf", blocks.get(0).competitionType());

        CanonicalStateStore store = replay(blocks);
        CompetitionClass s15 = store.get().state().competition().classes().get(1);
        assertEquals(1, s15.snapshot().roundOrHeat());
        assertEquals(List.of("5"), startNumbers(store, 1), "the second round of S15 keeps its own table to the end");
        assertEveryHintNamesARunnerOfItsClass(store, Map.of("Schüler S14 m", numbers(1, 3), "Schüler S15 m", numbers(4, 6)));
        assertEquals(7, store.get().state().finishHistory().hints().size(),
                "one per block, none for the two dropped and none for the two unchanged repeats (#225)");
    }

    /**
     * #203, WinLaufen 21.0, DSV-Sprint with three groups in Herren 31 and one in Damen 31. The
     * round stays 0; H1–H3 carry "Platz/Gruppe" of each heat for every group, "-/-" means no
     * result. A correction of heat 1 while heat 2 runs arrives in two blocks; WinLaufen then
     * forms the groups of heat 2 again from the corrected heat 1. The table is WinLaufen's current
     * calculation, not a record of the groups that ran, and Sprecher-Web keeps it as delivered.
     */
    @Test
    void dsvSprintDeliversPlaceAndGroupOfEveryHeatAndFormsThemAgainAfterACorrection() throws Exception {
        List<ResultBlock> blocks = read("/protocol/dsv-groups/server-stream.bin");

        assertEquals(90, blocks.size(), "22 prolog times, 3 × 22 heat finishes, 2 correction blocks");
        assertTrue(blocks.stream().allMatch(block -> block.competitionType().equals("DSV-Sprint")
                && block.roundOrHeat() == 0), "the round stays 0 in every heat");
        List<String> headers = List.of("Rang", "StNr", "Name, Vorname", "Verein", "Vbd", "H1", "H2", "H3",
                "RP", "Laufzeit", "Rückstand");
        assertTrue(blocks.stream().allMatch(block -> block.headers().equals(headers)));
        Pattern placeAndGroup = Pattern.compile("-/-|[1-6]/[1-3]");
        assertTrue(blocks.stream().flatMap(block -> block.rows().stream())
                .flatMap(row -> row.subList(5, 8).stream())
                .allMatch(value -> placeAndGroup.matcher(value).matches()));

        ResultBlock correctionStart = blocks.get(56);
        ResultBlock correctionEnd = blocks.get(57);
        assertEquals(List.of("-/-", "-/-", "-/-"), heats(correctionStart, "10"), "first block of the correction");
        assertEquals(List.of("5/1", "1/2", "-/-"), heats(correctionEnd, "10"),
                "ran heat 2 in group 1, counts to group 2 after the correction");
        assertEquals(List.of("4/1", "6/1", "-/-"), heats(correctionEnd, "16"),
                "ran heat 2 in group 2, counts to group 1 after the correction");

        CanonicalStateStore store = replay(blocks);
        var history = store.get().state().finishHistory();
        assertEquals(89, history.lastSequence(),
                "the first correction block points to an unchanged row and gives no hint (#225)");
        ClassSnapshot men = store.get().state().competition().classes().get(0).snapshot();
        assertEquals(headers, men.headers());
        assertEquals(18, men.rows().size());
        assertEquals(List.of("5/1", "1/2", "6/1"), heatsOf(men.rows(), "10"), "kept as WinLaufen delivered it");
    }

    private static List<String> heats(ResultBlock block, String startNumber) {
        return heatsOf(block.rows(), startNumber);
    }

    private static List<String> heatsOf(List<List<String>> rows, String startNumber) {
        return rows.stream().filter(row -> row.get(1).equals(startNumber)).findFirst()
                .orElseThrow().subList(5, 8);
    }

    private static void assertEveryHintNamesARunnerOfItsClass(CanonicalStateStore store, Map<String, List<String>> classes) {
        for (FinishHint hint : store.get().state().finishHistory().hints()) {
            assertTrue(classes.get(hint.className()).contains(startNumber(hint)),
                    "hint for " + startNumber(hint) + " under " + hint.className());
        }
    }

    private static List<String> startNumbers(CanonicalStateStore store, int classIndex) {
        ClassSnapshot table = store.get().state().competition().classes().get(classIndex).snapshot();
        int column = table.headers().indexOf("StNr");
        return table.rows().stream().map(row -> row.get(column)).toList();
    }

    private static List<String> numbers(int first, int last) {
        return IntStream.rangeClosed(first, last).mapToObj(String::valueOf).toList();
    }

    private static String startNumber(FinishHint hint) {
        return hint.row().get(hint.headers().indexOf("StNr"));
    }

    private static List<String> sortedByNumber(List<String> startNumbers) {
        return startNumbers.stream().sorted((a, b) -> Integer.compare(Integer.parseInt(a), Integer.parseInt(b))).toList();
    }

    private static boolean fallsBackToAnEarlierRound(List<ResultBlock> blocks) {
        Map<Integer, Integer> lastRound = new HashMap<>();
        boolean fallsBack = false;
        for (ResultBlock block : blocks) {
            Integer previous = lastRound.put(block.classIndex(), block.roundOrHeat());
            fallsBack |= previous != null && block.roundOrHeat() < previous;
        }
        return fallsBack;
    }

    private static CanonicalStateStore replay(List<ResultBlock> blocks) {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        blocks.forEach(store::result);
        return store;
    }

    private static List<ResultBlock> read(String resource) throws Exception {
        List<String> rejected = new ArrayList<>();
        List<ResultBlock> blocks = read(resource, rejected);
        assertEquals(List.of(), rejected, resource);
        return blocks;
    }

    /** Reads on after a rejected object, as the client does, and collects the reasons. */
    private static List<ResultBlock> read(String resource, List<String> rejected) throws Exception {
        List<ResultBlock> blocks = new ArrayList<>();
        try (InputStream source = ReferenceRecordingTest.class.getResourceAsStream(resource);
             ObjectInputStream input = new ObjectInputStream(source)) {
            WinLaufenProtocolReader reader = new WinLaufenProtocolReader(input, clock -> { }, blocks::add);
            while (true) {
                try {
                    reader.readNext();
                } catch (WinLaufenProtocolReader.ProtocolException skipped) {
                    rejected.add(skipped.getMessage());
                } catch (EOFException done) {
                    break;
                }
            }
        }
        return blocks;
    }
}
