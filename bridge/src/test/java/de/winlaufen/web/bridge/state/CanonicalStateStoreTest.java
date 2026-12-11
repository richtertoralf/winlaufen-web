package de.winlaufen.web.bridge.state;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.winlaufen.web.bridge.TestBlocks;
import de.winlaufen.web.bridge.source.winlaufen.ResultBlock;
import de.winlaufen.web.contract.ClassSnapshot;
import de.winlaufen.web.contract.ContractJson;
import de.winlaufen.web.contract.FinishHint;
import de.winlaufen.web.contract.PresentationConfig;
import de.winlaufen.web.contract.SnapshotEnvelope;
import de.winlaufen.web.contract.SourceHealth;
import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class CanonicalStateStoreTest {
    private static final List<String> HEADERS = List.of("Rang", "StNr");

    @Test void revisionsAndSnapshotReplacementAreAtomic() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.clock("12:00:00");
        assertEquals(1, store.get().sourceRevision());
        store.result(TestBlocks.block(0, 0, List.of(List.of("1", "101")), HEADERS));
        long first = store.get().state().competition().classes().get(0).snapshot().sourceRevision();
        store.result(TestBlocks.block(0, 0, List.of(List.of("2", "101")), HEADERS));
        var state = store.get();
        assertEquals(3, state.sourceRevision());
        assertTrue(state.state().competition().classes().get(0).snapshot().sourceRevision() > first);
        assertEquals("2", state.state().competition().classes().get(0).snapshot().rows().get(0).get(0));
        assertEquals(state.sourceRevision(), state.state().currentFinish().snapshotSourceRevision());
        assertEquals(0, state.state().currentFinish().rowIndex());
    }

    @Test void disconnectedStatePreservesCompetitionAndClock() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.clock("12:00:00");
        store.result(TestBlocks.block(1, 0, List.of(List.of("1", "120")), HEADERS));
        store.health(SourceHealth.STALE);
        assertEquals(SourceHealth.STALE, store.get().state().sourceHealth());
        assertEquals("12:00:00", store.get().state().clock());
        assertNotNull(store.get().state().competition());
        store.health(SourceHealth.DISCONNECTED);
        assertEquals(SourceHealth.DISCONNECTED, store.get().state().sourceHealth());
    }

    @Test void clockValuesRemainAuthoritativeAcrossEqualBackwardLargeAndMidnightSequences() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        for (String value : List.of("01:23:45", "01:23:45", "08:00:10", "07:15:00",
                "01:00:00", "20:00:00", "23:59:59", "00:00:00", "99:99:99")) {
            store.clock(value);
            assertEquals(value, store.get().state().clock());
            assertEquals(SourceHealth.CONNECTED, store.get().state().sourceHealth());
        }
    }

    @Test void serverMessageRemainsAvailableWithoutChangingCompetitionData() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.result(TestBlocks.block(0, 0, List.of(List.of("1", "101")), HEADERS));
        var competition = store.get().state().competition();
        store.message("Start verschiebt sich");
        assertEquals("Start verschiebt sich", store.get().state().message());
        assertSame(competition, store.get().state().competition());
    }

    /**
     * Each class table keeps the round value of the block that delivered it; the competition field
     * keeps the value of the latest block for existing consumers. Values are only passed on.
     */
    @Test void eachClassTableAndHintCarriesTheRoundOfItsOwnBlock() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.result(roundBlock(0, 2));
        store.result(roundBlock(1, 0));
        var competition = store.get().state().competition();
        assertEquals(2, competition.classes().get(0).snapshot().roundOrHeat());
        assertEquals(0, competition.classes().get(1).snapshot().roundOrHeat());
        assertEquals(0, competition.roundOrHeat());
        var hints = store.get().state().finishHistory().hints();
        assertEquals(2, hints.get(0).roundOrHeat());
        assertEquals(0, hints.get(1).roundOrHeat());
    }

    /**
     * {@code snapshot} is the most recent block of a class, whatever its round; nothing decides
     * which one is a finish. The table of every other round stays in {@code rounds}.
     */
    @Test void aBlockOfAnotherRoundReplacesTheLatestTableButKeepsEveryRoundTable() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.result(roundBlock(0, 3));
        store.result(roundBlock(0, 1));
        var men = store.get().state().competition().classes().get(0);
        assertEquals(1, men.snapshot().roundOrHeat());
        assertEquals(List.of(1, 3), men.rounds().stream().map(ClassSnapshot::roundOrHeat).toList());
        assertSame(men.snapshot(), men.rounds().get(0));
        assertEquals(List.of(3, 1), store.get().state().finishHistory().hints().stream()
                .map(hint -> hint.roundOrHeat()).toList());
    }

    @Test void aLaterBlockOfARoundReplacesOnlyTheTableOfThatRound() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.result(rows(0, 0, List.of(List.of("1", "101"))));
        store.result(rows(0, 1, List.of(List.of("1", "101"))));
        store.result(rows(0, 0, List.of(List.of("1", "101"), List.of("2", "102"))));
        var rounds = store.get().state().competition().classes().get(0).rounds();
        assertEquals(List.of(0, 1), rounds.stream().map(ClassSnapshot::roundOrHeat).toList());
        assertEquals(2, rounds.get(0).rows().size());
        assertEquals(1, rounds.get(1).rows().size());
        assertTrue(store.get().state().competition().classes().get(1).rounds().isEmpty(),
                "a class without any block has no round tables, authoritatively");
    }

    @Test void aChangedCompetitionStructureDiscardsTheRoundTablesOfTheOtherClasses() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.result(roundBlock(0, 0));
        store.result(roundBlock(1, 0));
        store.result(new ResultBlock("Standardwettkampf", 2, new String[]{"Männer", "Frauen"},
                new int[]{0, 0}, 0, 1, 0, 0, List.of(List.of("1", "101")), HEADERS));
        var classes = store.get().state().competition().classes();
        assertTrue(classes.get(0).rounds().isEmpty());
        assertEquals(1, classes.get(1).rounds().size());
    }

    /**
     * #254: WinLaufen changes the class list within the running competition, for example with a
     * late entry into an empty class. The tables of the other classes go, because they are kept by
     * class index, but no finish is undone, so the hints stay and the sequence goes on.
     */
    @Test void aChangedClassListKeepsTheFinishHistory() throws Exception {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.result(classBlock(new String[]{"Männer", "Frauen"}, 0, "1"));
        store.result(classBlock(new String[]{"Männer", "Frauen"}, 1, "6"));

        store.result(classBlock(new String[]{"Junioren", "Männer"}, 0, "6"));

        var history = store.get().state().finishHistory();
        assertEquals(3, history.lastSequence());
        assertEquals(List.of(1L, 2L, 3L), history.hints().stream().map(FinishHint::sequence).toList());
        assertEquals(List.of("Männer", "Frauen", "Junioren"), history.hints().stream().map(FinishHint::className).toList());
        assertNull(store.get().state().competition().classes().get(1).snapshot(), "no table of the previous class list");
        var envelope = new SnapshotEnvelope("local", "stream", store.get().sourceRevision(),
                store.get().state(), store.get().presentation());
        assertEquals(history, ContractJson.readSnapshot(ContractJson.snapshot(envelope)).state().finishHistory());
    }

    /** With the same structure a competition change is not visible, and nothing is discarded. */
    @Test void anUnchangedCompetitionStructureKeepsTheFinishHistory() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.result(classBlock(new String[]{"Männer", "Frauen"}, 0, "1"));
        store.result(classBlock(new String[]{"Männer", "Frauen"}, 1, "6"));
        store.result(classBlock(new String[]{"Männer", "Frauen"}, 0, "2"));

        var history = store.get().state().finishHistory();
        assertEquals(List.of(1L, 2L, 3L), history.hints().stream().map(FinishHint::sequence).toList());
    }

    /**
     * #254: WinLaufen switches the evaluation mode within the running competition and then sends a
     * new class list. That is no competition change: the tables of the other classes go, because
     * they are kept by class index, but nobody's finish is undone, so the hints stay.
     */
    @Test void switchingTheEvaluationModeKeepsTheFinishHistory() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.result(classBlock(new String[]{"Herren 21", "Damen 21"}, 0, "1"));
        store.result(classBlock(new String[]{"Herren 21", "Damen 21"}, 1, "6"));

        store.result(new ResultBlock("Standardwettkampf", 2, new String[]{"Männer", "Frauen"},
                new int[]{0, 0}, 0, 0, 0, 0, List.of(List.of("1", "2")), HEADERS));

        var state = store.get().state();
        assertEquals(List.of(1L, 2L, 3L), state.finishHistory().hints().stream().map(FinishHint::sequence).toList());
        assertEquals(List.of("Herren 21", "Damen 21", "Männer"),
                state.finishHistory().hints().stream().map(FinishHint::className).toList());
        assertNull(state.competition().classes().get(1).snapshot(), "no table of the previous mode");
    }

    /** #254: WinLaufen also changes the competition type within the running competition. */
    @Test void anotherCompetitionTypeKeepsTheFinishHistory() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.result(classBlock(new String[]{"Herren 21"}, 0, "1"));

        store.result(new ResultBlock("DSV-Sprint", 1, new String[]{"Herren 21"},
                new int[]{0}, 0, 0, 0, 0, List.of(List.of("1", "2")), HEADERS));

        var history = store.get().state().finishHistory();
        assertEquals(List.of(1L, 2L), history.hints().stream().map(FinishHint::sequence).toList());
    }

    /**
     * #166: the operator's new competition discards what belongs to the previous one and keeps
     * the source. Every copy of the state carries the statement until WinLaufen sends a result.
     */
    @Test void aNewCompetitionClearsTheCompetitionUntilTheFirstResultBlock() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.health(SourceHealth.CONNECTED);
        store.clock("10:00:00");
        store.message("Start verschiebt sich");
        store.result(classBlock(new String[]{"Männer", "Frauen"}, 0, "1"));
        store.result(classBlock(new String[]{"Männer", "Frauen"}, 1, "6"));

        store.newCompetition();

        var state = store.get().state();
        assertNull(state.competition());
        assertNull(state.currentFinish());
        assertNull(state.message());
        assertEquals(0, state.finishHistory().lastSequence());
        assertTrue(state.finishHistory().hints().isEmpty());
        assertEquals("10:00:00", state.clock());
        assertNotNull(state.clockSample());
        assertEquals(SourceHealth.CONNECTED, state.sourceHealth());
        assertTrue(state.competitionCleared());

        store.clock("10:00:01");
        store.message("Neuer Wettkampf");
        store.health(SourceHealth.DISCONNECTED);
        store.clockUnavailable();
        store.health(SourceHealth.CONNECTED);
        assertTrue(store.get().state().competitionCleared(), "every copy carries the statement");
        ContractJson.validateState(store.get().state(), store.get().presentation());

        store.result(classBlock(new String[]{"Männer", "Frauen"}, 0, "2"));

        var competition = store.get().state().competition();
        assertFalse(store.get().state().competitionCleared());
        assertEquals("2", competition.classes().get(0).snapshot().rows().get(0).get(1));
        assertNull(competition.classes().get(1).snapshot(), "nothing of the previous competition");
        assertEquals(List.of(1L), store.get().state().finishHistory().hints().stream()
                .map(FinishHint::sequence).toList());
    }

    /** The block order of the recorded running competition, replayed with its original values. */
    @Test void recordedRunningCaptureKeepsItsDeliveredRoundOnEveryTable() throws Exception {
        JsonNode capture = new ObjectMapper().readTree(
                Path.of("..", "testdata", "protocol", "running", "decoded.json").toFile());
        JsonNode meta = capture.get("competition");
        String[] classes = new ObjectMapper().treeToValue(meta.get("classes"), String[].class);
        int[] rounds = new ObjectMapper().treeToValue(meta.get("round_count_or_team_size"), int[].class);
        List<String> headers = List.of(new ObjectMapper().treeToValue(meta.get("headers"), String[].class));

        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        for (JsonNode block : capture.get("blocks")) {
            List<List<String>> rows = new ArrayList<>();
            block.get("rows").forEach(row -> rows.add(List.of(
                    new ObjectMapper().convertValue(row, String[].class))));
            store.result(new ResultBlock(meta.get("type").asText(), meta.get("evaluation_mode").asInt(),
                    classes, rounds, meta.get("winspringen_position").asInt(),
                    block.get("class_index").asInt(), meta.get("round_or_heat").asInt(),
                    block.get("current_finish_index").asInt(), rows, headers));
        }

        var competition = store.get().state().competition();
        for (var item : competition.classes()) {
            assertEquals(meta.get("round_or_heat").asInt(), item.snapshot().roundOrHeat(), item.name());
            assertEquals(0, item.roundsOrTeamSize());
        }
        assertEquals(capture.get("blocks").size(), store.get().state().finishHistory().hints().size());
        store.get().state().finishHistory().hints()
                .forEach(hint -> assertEquals(0, hint.roundOrHeat()));
    }

    private static ResultBlock rows(int classIndex, int roundOrHeat, List<List<String>> rows) {
        return new ResultBlock("Standardwettkampf", 1, new String[]{"U13 m", "U13 w"},
                new int[]{1, 1}, 0, classIndex, roundOrHeat, 0, rows, HEADERS);
    }

    private static ResultBlock classBlock(String[] classNames, int classIndex, String bib) {
        return new ResultBlock("Standardwettkampf", 1, classNames, new int[classNames.length], 0,
                classIndex, 0, 0, List.of(List.of("1", bib)), HEADERS);
    }

    private static ResultBlock roundBlock(int classIndex, int roundOrHeat) {
        return new ResultBlock("Standardwettkampf", 1, new String[]{"U13 m", "U13 w"},
                new int[]{0, 0}, 0, classIndex, roundOrHeat, 0, List.of(List.of("1", "101")), HEADERS);
    }

    /** #23: a zone changed in Bridge Control applies from the next clock telegram on. */
    @Test
    void aChangedZoneAppliesFromTheNextClockTelegram() {
        CanonicalStateStore store = new CanonicalStateStore(PresentationConfig.defaults(), null);
        store.clock("10:00:00");
        assertEquals("Europe/Berlin", store.get().state().clockSample().competitionTimeZone());
        assertEquals(de.winlaufen.web.contract.CompetitionTimeZoneSource.APPLICATION_DEFAULT,
                store.competitionTimeZoneSource());

        store.competitionTimeZone("America/New_York");
        assertEquals("Europe/Berlin", store.get().state().clockSample().competitionTimeZone(),
                "the sample already taken stays as it was");
        store.clock("10:00:01");
        assertEquals("America/New_York", store.get().state().clockSample().competitionTimeZone());
        assertEquals(de.winlaufen.web.contract.CompetitionTimeZoneSource.CONFIGURED, store.competitionTimeZoneSource());

        store.competitionTimeZone(null);
        assertEquals("Europe/Berlin", store.competitionTimeZone());
    }

}
