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
 * #158: a start list from the last export and the last competition file together.
 *
 * <p>The competition file is the fictive pursuit {@code J0b.wtk} (14 participants, bibs 1–7 and
 * 21–27); its export is {@code J0b.csv}. The exports in these tests are made-up variations of it.
 */
class StartListTwoFilesTest {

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
        try (InputStream input = StartListTwoFilesTest.class.getResourceAsStream("/wtk/J0b.wtk")) {
            return StartListParser.parse(input.readAllBytes(), "Serie.wtk");
        }
    }

    private static StartListImport export(String csv) {
        return StartListParser.parse(csv.getBytes(StandardCharsets.UTF_8), "Startliste.csv");
    }

    /** The export of J0b, with {@code edit} applied to its text. */
    private static StartListImport exportOfJ0b(String from, String to) throws IOException {
        try (InputStream input = StartListTwoFilesTest.class.getResourceAsStream("/wtk/J0b.csv")) {
            String csv = new String(input.readAllBytes(), Charset.forName("windows-1252"));
            assertTrue(from.isEmpty() || csv.contains(from), from);
            return export(from.isEmpty() ? csv : csv.replace(from, to));
        }
    }

    private static StartListEntry bib(CanonicalStartList list, String bib) {
        return list.entries().stream().filter(entry -> entry.bib().equals(bib)).findFirst()
                .orElseThrow();
    }

    @Test
    void theCompetitionFileAloneCarriesComputedValuesAndTenderData() throws Exception {
        CanonicalStartList list = store().replace(wtk());

        assertEquals(1, list.generation());
        assertEquals(StartListSource.IMPORT_WTK, list.source());
        assertEquals(14, list.entries().size());
        assertEquals("11:00:13", bib(list, "2").startTime());
        assertEquals(List.of("className", "startTime", "course"), bib(list, "2").computed());
        assertNotNull(list.competitionInfo());
        assertTrue(list.hasCompetitionFile());
        assertEquals(List.of(), list.deviations());
    }

    @Test
    void equalValuesFromTheExportCountAsImported() throws Exception {
        StartListStore store = store();
        store.replace(wtk());
        CanonicalStartList list = store.replace(exportOfJ0b("", ""));

        assertEquals(2, list.generation());
        assertEquals(StartListSource.IMPORT_CSV, list.source());
        assertEquals(2, list.files().size());
        assertEquals(List.of(), bib(list, "2").computed(), "the export confirms every value");
        assertEquals(List.of(), list.deviations());
        assertNotNull(list.competitionInfo(), "the tender data stay with a later export");
    }

    @Test
    void anEmptyExportValueNeverOverridesTheCompetitionFile() throws Exception {
        StartListStore store = store();
        store.replace(wtk());
        // An export taken before WinLaufen showed the start list: pursuit start time empty.
        CanonicalStartList list = store.replace(exportOfJ0b(";2;Herren 21;10.0;11:00:13;",
                ";2;Herren 21;10.0;;"));

        assertEquals("11:00:13", bib(list, "2").startTime());
        assertEquals(List.of("startTime"), bib(list, "2").computed());
        assertEquals(List.of(), list.deviations(), "an empty value is no contradiction");
    }

    @Test
    void theNewerFileWinsAndTheDifferenceIsReported() throws Exception {
        StartListStore store = store();
        store.replace(wtk());
        CanonicalStartList list = store.replace(exportOfJ0b(";2;Herren 21;10.0;11:00:13;",
                ";2;Herren 21;10.0;11:00:14;"));

        assertEquals("11:00:14", bib(list, "2").startTime(), "the export is newer");
        assertEquals(List.of(new StartListDeviation("2", "startTime", "11:00:14", "11:00:13")),
                list.deviations());

        list = store.replace(wtk());
        assertEquals("11:00:13", bib(list, "2").startTime(), "now the competition file is newer");
        assertEquals(List.of("startTime"), bib(list, "2").computed());
        assertEquals(1, list.deviations().size());
    }

    @Test
    void anEntryInOnlyOneFileIsTakenOverAndReported() throws Exception {
        StartListStore store = store();
        store.replace(wtk());
        CanonicalStartList list = store.replace(export("""
                        Name;Vorname;Verein;Verband;StNr;Klasse;Strecke;Startzeit
                        NACHMELDUNG;Nora;SV Beispiel;TSV;99;Damen 21;5.0;11:30:00
                        """));

        assertEquals(15, list.entries().size());
        assertEquals("NACHMELDUNG", bib(list, "99").lastName());
        assertEquals(15, list.deviations().size(), "14 only in the competition file, 1 only in the export");
        assertEquals(new StartListDeviation("99", "entry", "vorhanden", ""),
                list.deviations().getFirst());
    }

    @Test
    void aNewExportReplacesOnlyTheOldExport() throws Exception {
        StartListStore store = store();
        store.replace(wtk());
        store.replace(exportOfJ0b(";2;Herren 21;10.0;11:00:13;", ";2;Herren 21;10.0;11:00:14;"));
        CanonicalStartList list = store.replace(exportOfJ0b(";3;Herren 21;10.0;11:00:30;",
                ";3;Herren 21;10.0;11:00:31;"));

        assertEquals(3, list.generation());
        assertEquals(2, list.files().size());
        assertEquals("11:00:13", bib(list, "2").startTime(),
                "the value the old export had overridden applies again");
        assertEquals("11:00:31", bib(list, "3").startTime());
    }

    @Test
    void bothFilesSurviveARestartOfTheBridge() throws Exception {
        StartListStore store = store();
        store.replace(wtk());
        CanonicalStartList saved = store.replace(exportOfJ0b(";2;Herren 21;10.0;11:00:13;",
                ";2;Herren 21;10.0;11:00:14;"));

        CanonicalStartList reopened = store().current();

        assertEquals(saved.generation(), reopened.generation(), "a restart is no new import");
        assertEquals(saved.entries(), reopened.entries());
        assertEquals(saved.files(), reopened.files());
        assertEquals(saved.competitionInfo(), reopened.competitionInfo());
        assertEquals(saved.deviations(), reopened.deviations());
    }

    @Test
    void aNewCompetitionDiscardsBothFiles() throws Exception {
        StartListStore store = store();
        store.replace(wtk());
        store.replace(exportOfJ0b("", ""));

        CanonicalStartList list = store.restart(null);
        assertFalse(list.isPresent());
        assertEquals(List.of(), list.files());

        list = store.restart(wtk());
        assertEquals(1, list.generation());
        assertEquals(1, list.files().size());
    }

    @Test
    void aFileOfTheFormatBefore158IsReadAsAnExport() throws Exception {
        Path file = temp.resolve("startlist.properties");
        Files.writeString(file, """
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
        assertEquals(1, list.files().size());
        assertTrue(list.files().getFirst().isExport());
        assertEquals("10:00:15", list.entries().getFirst().startTime());
        assertNull(list.competitionInfo());
        assertFalse(list.hasCompetitionFile());
    }
}
