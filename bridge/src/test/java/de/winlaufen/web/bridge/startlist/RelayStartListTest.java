package de.winlaufen.web.bridge.startlist;

import de.winlaufen.web.contract.StartListMember;
import java.nio.charset.Charset;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The relay start-list export of WinLaufen (#74): one row per team, numbered column groups for
 * the members. The header has the shape of the observed export; all names are invented.
 */
class RelayStartListTest {

    private static final String HEADER = "Name;Vorname 1;Name 1;Verein 1;Laufzeit 1;Schießen 1;"
            + "Vorname 2;Name 2;Verein 2;Laufzeit 2;Schießen 2;"
            + "Vorname 3;Name 3;Verein 3;Laufzeit 3;Schießen 3;"
            + "Verein;Verband;StNr;Klasse;Strecke;Startzeit;";

    private static final String EXPORT = HEADER + "\r\n"
            + "Waldläufer I;Anna;MUSTER;SV Höhenweg;;;Berta;BEISPIEL;SV Höhenweg;;;"
            + "Clara;PROBE;SC Talgrund;;;;SVS;1;Damen;3x5;10:30:00;\r\n"
            + "Bergteam;Doris;TEST;WSV Nord;;;;;;;;Erika;MODELL;WSV Nord;;;WSV Nord;SVS;2;Damen;"
            + "3x5;10:30:00;\r\n";

    @TempDir
    Path temp;

    /** Windows-1252 and a semicolon, like the real export. */
    private static StartListImport parse(String text) {
        return StartListParser.parse(text.getBytes(Charset.forName("windows-1252")),
                "Staffel.csv");
    }

    @Test
    void oneEntryPerTeamWithTeamNameAndMembers() {
        StartListImport parsed = parse(EXPORT);

        assertEquals("Windows-1252", parsed.encoding());
        assertEquals(2, parsed.entries().size());
        StartListEntry team = parsed.entries().get(0);
        assertEquals("1", team.bib());
        assertEquals("Damen", team.className());
        assertEquals("10:30:00", team.startTime());
        assertEquals("3x5", team.course());
        assertEquals("SVS", team.association());
        assertEquals("Waldläufer I", team.teamName());
        assertEquals("", team.lastName(), "the surname field never carries the team name");
        assertEquals("", team.firstName());
        assertEquals("", team.club(), "the team-level Verein is empty in this row");
        assertEquals(List.of(
                new StartListMember(1, "Anna", "MUSTER", "SV Höhenweg"),
                new StartListMember(2, "Berta", "BEISPIEL", "SV Höhenweg"),
                new StartListMember(3, "Clara", "PROBE", "SC Talgrund")), team.members());
    }

    @Test
    void anEmptyGroupIsLeftOutAndPositionsAreNotCompacted() {
        StartListEntry team = parse(EXPORT).entries().get(1);

        assertEquals("WSV Nord", team.club());
        assertEquals(List.of(
                new StartListMember(1, "Doris", "TEST", "WSV Nord"),
                new StartListMember(3, "Erika", "MODELL", "WSV Nord")), team.members());
    }

    @Test
    void runTimeAndShootingColumnsAreNotTakenOver() {
        String withValues = EXPORT.replace("SV Höhenweg;;;Berta", "SV Höhenweg;12:34,5;0 1;Berta");

        assertEquals(parse(EXPORT).entries(), parse(withValues).entries());
    }

    @Test
    void anIndividualExportHasNoTeam() {
        StartListEntry entry = StartListParser.parse(
                "Name;Vorname;StNr;Klasse\r\nMUSTER;Max;7;H30\r\n".getBytes(), "e.csv")
                .entries().getFirst();

        assertEquals("MUSTER", entry.lastName());
        assertEquals("Max", entry.firstName());
        assertEquals("", entry.teamName());
        assertEquals(List.of(), entry.members());
    }

    @Test
    void anyOtherUnknownColumnIsStillRejected() {
        for (String column : List.of("Rang", "Name 11", "Vorname 0", "Startnummer 1", "Gesamtzeit")) {
            StartListFormatException ex = assertThrows(StartListFormatException.class,
                    () -> parse(HEADER + column + "\r\n"));
            assertTrue(ex.getMessage().contains("Unbekannte Spalte: " + column), ex.getMessage());
        }
    }

    @Test
    void anUnnumberedFirstNameNextToTeamColumnsIsRefused() {
        StartListFormatException ex = assertThrows(StartListFormatException.class,
                () -> parse("Name;Vorname;Vorname 1;Name 1;StNr;Klasse\r\nA;B;C;D;1;K\r\n"));
        assertTrue(ex.getMessage().contains("Vorname"), ex.getMessage());
    }

    @Test
    void teamsSurviveARestartOfTheBridge() throws Exception {
        Path file = temp.resolve("startlist.properties");
        CanonicalStartList adopted = StartListStore.open(file).replace(parse(EXPORT));

        assertEquals(adopted.entries(), StartListStore.open(file).current().entries());
    }

    @Test
    void aStoredFileFromBeforeTheTeamFieldsStillReads() throws Exception {
        Path file = temp.resolve("startlist.properties");
        java.nio.file.Files.writeString(file, """
                startlist.version=1
                startlist.generation=3
                startlist.source=IMPORT_CSV
                entries.count=1
                entries.0.bib=7
                entries.0.class=H30
                entries.0.lastName=MUSTER
                """);

        StartListEntry entry = StartListStore.open(file).current().entries().getFirst();
        assertEquals("MUSTER", entry.lastName());
        assertEquals("", entry.teamName());
        assertEquals(List.of(), entry.members());
    }
}
