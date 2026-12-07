package de.winlaufen.web.bridge.startlist;

import de.winlaufen.web.contract.ClassSnapshot;
import de.winlaufen.web.contract.Competition;
import de.winlaufen.web.contract.CompetitionClass;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * #199: a start list with heat start times publishes only released heats. The release is kept
 * with the start list: by the operator, by results and by recorded start times, never guessed from
 * factory defaults.
 */
class HeatReleaseTest {

    @TempDir
    Path temp;

    /** Planned times only, as WinLaufen exports them after the draw. */
    private static final String PLANNED = """
            StNr;Klasse;Startzeit Heat 1;Startzeit Heat 2;Startzeit Heat 3;Startzeit Heat 4
            1;Herren 21;17:40:00;18:00:00;11:00:00;11:30:00
            2;Herren 21;17:40:30;18:00:30;11:00:30;11:30:30
            """;

    /** Heat 2 with a recorded start time, which WinLaufen writes with hundredths. */
    private static final String RECORDED = """
            StNr;Klasse;Startzeit Heat 1;Startzeit Heat 2;Startzeit Heat 3;Startzeit Heat 4
            1;Herren 21;17:40:00;18:00:01.20;11:00:00;11:30:00
            2;Herren 21;17:40:30;18:00:30;11:00:30;11:30:30
            """;

    private static StartListImport parse(String csv) {
        return StartListParser.parse(csv.getBytes(StandardCharsets.UTF_8), "ts.csv");
    }

    private StartListStore store() throws Exception {
        return StartListStore.open(temp.resolve("startlist.properties"));
    }

    @Test
    void anExportMarksTheHeatsWithARecordedStartTime() {
        assertEquals(Set.of(), parse(PLANNED).recordedHeats(), "planned times carry no fraction");
        assertEquals(Set.of(1), parse(RECORDED).recordedHeats());
        assertEquals(Set.of(), parse("StNr;Klasse;Startzeit\n1;U16;10:00:15.3\n").recordedHeats(),
                "a start list without heats has no heats to release");
    }

    @Test
    void theOperatorsReleaseIsANewGenerationAndSurvivesARestart() throws Exception {
        StartListStore store = store();
        store.replace(parse(PLANNED));

        CanonicalStartList released = store.releaseHeats(Set.of(0, 1));

        assertEquals(2, released.generation(), "a changed release changes what is published");
        assertEquals(Set.of(0, 1), store().current().release().manual());
        assertEquals(released.generation(), store.releaseHeats(Set.of(0, 1)).generation(),
                "the same release again changes nothing");
    }

    @Test
    void aReimportKeepsTheReleaseAndANewCompetitionEndsIt() throws Exception {
        StartListStore store = store();
        store.replace(parse(PLANNED));
        store.releaseHeats(Set.of(0));
        store.releaseByResults(Set.of(1));

        CanonicalStartList reimported = store.replace(parse(RECORDED));
        assertEquals(Set.of(0), reimported.release().manual());
        assertEquals(Set.of(1), reimported.release().results());
        assertEquals(Set.of(1), reimported.release().recorded(), "recorded heats come with the file");

        CanonicalStartList restarted = store.restart(parse(PLANNED));
        assertEquals(HeatRelease.NONE, restarted.release());
        assertEquals(HeatRelease.NONE, store().current().release());
    }

    /** A competition file is imported only for a good reason and starts without release. */
    @Test
    void aCompetitionFileResetsTheReleaseAndAnExportDoesNot() throws Exception {
        StartListStore store = store();
        store.replace(parse(PLANNED));
        store.releaseHeats(Set.of(0));
        store.releaseByResults(Set.of(1));

        CanonicalStartList file = store.replace(new StartListImport(StartListSource.IMPORT_WTK,
                "ts.wtk", parse(PLANNED).entries(), "WTK", null, List.of(), Set.of(2)));

        assertEquals(HeatRelease.NONE.withRecorded(Set.of(2)), file.release());
    }

    @Test
    void resultsReleaseOnlyNewHeatsAndWriteOnlyThen() throws Exception {
        StartListStore store = store();
        store.replace(parse(PLANNED));

        CanonicalStartList first = store.releaseByResults(Set.of(0));
        assertEquals(2, first.generation());
        assertSame(first, store.releaseByResults(Set.of(0)), "nothing new, nothing written");
    }

    @Test
    void withoutAStartListNothingCanBeReleased() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> store().releaseHeats(Set.of(0)));
    }

    // --- Results (#199) ------------------------------------------------------------------------

    private static Competition competition(String type, String className, Integer... heats) {
        List<ClassSnapshot> rounds = java.util.Arrays.stream(heats)
                .map(heat -> new ClassSnapshot(1, List.of("Rang", "StNr"), List.of(List.of("1", "1")), heat))
                .toList();
        return new Competition(type, 0, 1, 0, heats[heats.length - 1],
                List.of(new CompetitionClass(0, className, 0, rounds.getLast(), rounds)));
    }

    @Test
    void resultsReleaseTheirHeatOnlyForACompetitionWithHeatsAndAClassOfTheStartList() {
        CanonicalStartList list = new CanonicalStartList(1, StartListSource.IMPORT_CSV, "ts.csv",
                parse(PLANNED).entries());

        assertEquals(Set.of(0, 1), HeatResults.heats(competition("Techniksprint", "Herren 21", 0, 1), list));
        assertEquals(Set.of(0), HeatResults.heats(competition("Target Sprint", " Herren 21 ", 0), list),
                "class names are compared without surrounding spaces (#177)");
        assertEquals(Set.of(), HeatResults.heats(competition("Standardwettkampf", "Herren 21", 0, 1), list),
                "a round of another competition type is a timing point or a leg, not a heat");
        assertEquals(Set.of(), HeatResults.heats(competition("Techniksprint", "Damen 21", 0, 1), list),
                "results of a class that is not in the start list belong to another competition");
        assertEquals(Set.of(), HeatResults.heats(null, list));
    }
}
