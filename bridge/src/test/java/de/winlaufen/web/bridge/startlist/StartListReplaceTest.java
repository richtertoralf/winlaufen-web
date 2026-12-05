package de.winlaufen.web.bridge.startlist;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * #158: an export and a competition file alike replace the whole start list; nothing is merged.
 * Only the tender data of the last competition file survive the import of an export.
 *
 * <p>The competition file is the fictive pursuit {@code J0b.wtk} (14 participants, bibs 1–7 and
 * 21–27); its export is {@code J0b.csv}. The exports in these tests are variations of it for the
 * usual changes during a competition: withdrawal, late entry on a freed bib, a cleared value.
 */
class StartListReplaceTest {

    @TempDir
    Path temp;

    /** Each call is one second later, so the import order is the order of the calls. */
    private static final class Ticking extends Clock {
        private Instant now = Instant.parse("2031-11-21T08:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            now = now.plusSeconds(1);
            return now;
        }
    }

    private final Clock clock = new Ticking();

    private StartListStore store() throws IOException {
        return StartListStore.open(temp.resolve("startlist.properties"), clock);
    }

    private static StartListImport wtk() throws IOException {
        try (InputStream input = StartListReplaceTest.class.getResourceAsStream("/wtk/J0b.wtk")) {
            return StartListParser.parse(input.readAllBytes(), "Serie.wtk");
        }
    }

    /** The export of J0b with {@code from} replaced by {@code to}. */
    private static StartListImport export(String from, String to) throws IOException {
        try (InputStream input = StartListReplaceTest.class.getResourceAsStream("/wtk/J0b.csv")) {
            String csv = new String(input.readAllBytes(), Charset.forName("windows-1252"));
            assertTrue(from.isEmpty() || csv.contains(from), from);
            return StartListParser.parse((from.isEmpty() ? csv : csv.replace(from, to))
                    .getBytes(StandardCharsets.UTF_8), "Startliste.csv");
        }
    }

    private static StartListEntry bib(CanonicalStartList list, String bib) {
        return list.entries().stream().filter(entry -> entry.bib().equals(bib)).findFirst()
                .orElse(null);
    }

    @Test
    void theCompetitionFileCarriesComputedValuesAndTenderData() throws Exception {
        CanonicalStartList list = store().replace(wtk());

        assertEquals(1, list.generation());
        assertEquals(StartListSource.IMPORT_WTK, list.source());
        assertEquals(14, list.entries().size());
        assertEquals("11:00:13", bib(list, "2").startTime());
        assertEquals(List.of("className", "startTime", "course"), bib(list, "2").computed());
        assertNotNull(list.competitionInfo());
        assertEquals("Serie.wtk", list.competitionInfoOrigin().sourceLabel());
        assertEquals(list.importedAt(), list.competitionInfoOrigin().importedAt());
        assertTrue(list.hasCompetitionFile());
        assertEquals(0, list.changes().count(), "nothing to compare with");
    }

    @Test
    void anExportReplacesTheEntriesAndKeepsTheTenderData() throws Exception {
        StartListStore store = store();
        CanonicalStartList fromWtk = store.replace(wtk());
        CanonicalStartList list = store.replace(export("", ""));

        assertEquals(2, list.generation());
        assertEquals(StartListSource.IMPORT_CSV, list.source());
        assertEquals(List.of(), bib(list, "2").computed(), "the entries come from the export");
        assertEquals(fromWtk.competitionInfo(), list.competitionInfo());
        assertEquals(fromWtk.competitionInfoOrigin(), list.competitionInfoOrigin());
        assertTrue(list.hasCompetitionFile());
        assertEquals(0, list.changes().count(), "the same participants and values");
    }

    @Test
    void aWithdrawnParticipantDoesNotComeBackFromTheCompetitionFile() throws Exception {
        StartListStore store = store();
        store.replace(wtk());
        CanonicalStartList list = store.replace(export(
                "CASPERSEN;Mika;SV Testdorf;TSV;3;Herren 21;10.0;11:00:30;2000;m;;\r\n", ""));

        assertNull(bib(list, "3"));
        assertEquals(13, list.entries().size());
        assertEquals(List.of(new StartListChange("3", "Herren 21", "removed", "CASPERSEN Mika", "")),
                list.changes().changes());
    }

    @Test
    void aLateEntryOnAFreedBibIsOnlyTheNewPerson() throws Exception {
        StartListStore store = store();
        store.replace(wtk());
        CanonicalStartList list = store.replace(export(
                "CASPERSEN;Mika;SV Testdorf;TSV;3;Herren 21;10.0;11:00:30;2000;m;;",
                "NACHMELDUNG;Nils;;TSV;3;Herren 21;10.0;11:00:30;;m;;"));

        StartListEntry entry = bib(list, "3");
        assertEquals("NACHMELDUNG", entry.lastName());
        assertEquals("", entry.club(), "no value of the withdrawn participant survives");
        assertEquals("", entry.birthYear());
        assertEquals(4, list.changes().count(), "name, first name, club and birth year");
    }

    @Test
    void anEmptyValueOfTheExportIsEmptyAndTheOperatorIsWarned() throws Exception {
        StartListStore store = store();
        store.replace(wtk());
        // A pursuit exported before WinLaufen showed the start list: start times empty.
        CanonicalStartList list = store.replace(export(";2;Herren 21;10.0;11:00:13;",
                ";2;Herren 21;10.0;;"));

        assertEquals("", bib(list, "2").startTime());
        assertEquals(1, list.changes().emptiedStartTimes());
        assertEquals(new StartListChange("2", "Herren 21", "startTime", "11:00:13", ""),
                list.changes().changes().getFirst());
    }

    @Test
    void aCompetitionFileAfterAnExportReplacesTheEntriesAgain() throws Exception {
        StartListStore store = store();
        store.replace(export(";2;Herren 21;10.0;11:00:13;", ";2;Herren 21;10.0;;"));
        CanonicalStartList list = store.replace(wtk());

        assertEquals("11:00:13", bib(list, "2").startTime());
        assertEquals(List.of("className", "startTime", "course"), bib(list, "2").computed());
        assertEquals(1, list.changes().count());
    }

    @Test
    void onlyANewCompetitionFileOrANewCompetitionDiscardsTheTenderData() throws Exception {
        StartListStore store = store();
        store.replace(wtk());
        store.replace(export("", ""));
        assertNotNull(store.current().competitionInfo());

        CanonicalStartList list = store.restart(export("", ""));
        assertEquals(1, list.generation());
        assertNull(list.competitionInfo(), "a new competition starts without the old tender data");
        assertNull(list.competitionInfoOrigin());

        list = store.restart(null);
        assertFalse(list.isPresent());
    }

    @Test
    void tenderDataAndOriginSurviveARestartOfTheBridge() throws Exception {
        StartListStore store = store();
        store.replace(wtk());
        CanonicalStartList saved = store.replace(export("", ""));

        CanonicalStartList reopened = store().current();

        assertEquals(saved.generation(), reopened.generation(), "a restart is no new import");
        assertEquals(saved.entries(), reopened.entries());
        assertEquals(saved.importedAt(), reopened.importedAt());
        assertEquals(saved.competitionInfo(), reopened.competitionInfo());
        assertEquals(saved.competitionInfoOrigin(), reopened.competitionInfoOrigin());
        assertEquals(0, reopened.changes().count(), "the check belongs to the import, not the file");
    }

    @Test
    void computedFieldsSurviveARestartOfTheBridge() throws Exception {
        CanonicalStartList saved = store().replace(wtk());

        assertEquals(saved.entries(), store().current().entries());
    }

    @Test
    void aFileOfAnOlderBridgeReadsWithoutTheNewValues() throws Exception {
        Files.writeString(temp.resolve("startlist.properties"), """
                startlist.version=1
                startlist.generation=4
                startlist.source=IMPORT_CSV
                startlist.sourceLabel=alt.csv
                entries.count=1
                entries.0.bib=12
                entries.0.class=U16
                entries.0.startTime=10\\:00\\:15
                """, StandardCharsets.ISO_8859_1);

        CanonicalStartList list = store().current();

        assertEquals(4, list.generation());
        assertEquals("10:00:15", list.entries().getFirst().startTime());
        assertNull(list.importedAt());
        assertNull(list.competitionInfo());
        assertFalse(list.hasCompetitionFile());
    }
}
