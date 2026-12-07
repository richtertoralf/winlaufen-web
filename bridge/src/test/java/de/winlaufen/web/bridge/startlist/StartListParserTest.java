package de.winlaufen.web.bridge.startlist;

import org.junit.jupiter.api.Test;

import de.winlaufen.web.contract.StartListMember;
import java.lang.reflect.RecordComponent;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StartListParserTest {

    /** The header of a real export: comma separated and ending on a trailing separator. */
    private static final String HEADER =
            "Name,Vorname,Verein,Verband,StNr,Klasse,Strecke,Startzeit,Jahrgang,Geschlecht,Nation,";

    private static byte[] windows1252(String text) {
        return text.getBytes(Charset.forName("windows-1252"));
    }

    private static StartListImport parseCsv(String text) {
        return StartListParser.parse(text.getBytes(StandardCharsets.UTF_8), "startliste.csv");
    }

    // --- CSV shape -----------------------------------------------------------------------------

    @Test
    void readsCommaSeparatedCsv() {
        StartListImport parsed = parseCsv(HEADER + "\r\n"
                + "MÜLLER,Anna,Verein Eins,SVSAC,7,U16,5.0,10:00:15,2010,w,GER,\r\n");

        assertEquals(StartListSource.IMPORT_CSV, parsed.source());
        assertEquals("startliste.csv", parsed.sourceLabel());
        assertEquals(1, parsed.entries().size());
        StartListEntry entry = parsed.entries().getFirst();
        assertEquals("7", entry.bib());
        assertEquals("U16", entry.className());
        assertEquals("10:00:15", entry.startTime());
        assertEquals("MÜLLER", entry.lastName());
        assertEquals("Anna", entry.firstName());
        assertEquals("Verein Eins", entry.club());
        assertEquals("SVSAC", entry.association());
        assertEquals("5.0", entry.course());
        assertEquals("2010", entry.birthYear());
        assertEquals("w", entry.gender());
        assertEquals("GER", entry.nation());
    }

    @Test
    void readsSemicolonSeparatedCsv() {
        StartListImport parsed = parseCsv(HEADER.replace(',', ';') + "\r\n"
                + "MEIER;Ben;Verein Zwei;BSV;8;U18;7.5;11:02:03;2008;m;AUT;\r\n");

        assertEquals(1, parsed.entries().size());
        assertEquals("8", parsed.entries().getFirst().bib());
        assertEquals("U18", parsed.entries().getFirst().className());
        assertEquals("MEIER", parsed.entries().getFirst().lastName());
    }

    @Test
    void acceptsAUtf8ByteOrderMark() {
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] text = (HEADER + "\r\nMÜLLER,Anna,V,LV,7,U16,5,10:00:15,2010,w,GER,\r\n")
                .getBytes(StandardCharsets.UTF_8);
        byte[] data = new byte[bom.length + text.length];
        System.arraycopy(bom, 0, data, 0, bom.length);
        System.arraycopy(text, 0, data, bom.length, text.length);

        StartListImport parsed = StartListParser.parse(data, "startliste.csv");

        assertEquals("MÜLLER", parsed.entries().getFirst().lastName());
        assertEquals("7", parsed.entries().getFirst().bib());
    }

    @Test
    void decodesWindows1252Umlauts() {
        byte[] data = windows1252(HEADER + "\r\n"
                + "BÖRNER,Alwin,Blau Weiß Zwenkau,SBW,5,Schüler U12 m,0.8,10:01:00,2015,m,GER,\r\n");

        StartListImport parsed = StartListParser.parse(data, "startliste.csv");

        assertEquals("BÖRNER", parsed.entries().getFirst().lastName());
        assertEquals("Blau Weiß Zwenkau", parsed.entries().getFirst().club());
        assertEquals("Schüler U12 m", parsed.entries().getFirst().className());
    }

    /** #38: Windows-1252 is read strictly; Scandinavian and French letters stay readable. */
    @Test
    void namesTheEncodingAndKeepsWesternEuropeanLetters() {
        StartListImport western = StartListParser.parse(windows1252(HEADER + "\r\n"
                + "LEFÈVRE,Søren,Åre Ski,NOR,9,Herren,10,10:00:00,1990,m,NOR,\r\n"), "startliste.csv");
        assertEquals("Windows-1252", western.encoding());
        assertEquals("Søren", western.entries().getFirst().firstName());
        assertEquals("LEFÈVRE", western.entries().getFirst().lastName());

        assertEquals("UTF-8", parseCsv(HEADER + "\r\nMÜLLER,Anna,V,S,7,U16,5,10:00:15,2010,w,GER,\r\n").encoding());
    }

    /** #38: a byte Windows-1252 does not assign is refused with byte, line and remedy. */
    @Test
    void refusesAFileInAnotherEncodingInsteadOfGuessing() {
        byte[] data = (HEADER + "\r\nTAPAL,Jan,V,CZE,3,Herren,10,10:00:00,1990,m,CZE,\r\n")
                .getBytes(Charset.forName("windows-1250"));
        data[HEADER.length() + 2] = (byte) 0x8D; // Windows-1250: Ť, unassigned in Windows-1252

        StartListFormatException refused = assertThrows(StartListFormatException.class,
                () -> StartListParser.parse(data, "startliste.csv"));
        assertTrue(refused.getMessage().contains("Byte 0x8D in Zeile 2"), refused.getMessage());
        assertTrue(refused.getMessage().contains("als XLSX exportieren"), refused.getMessage());
        assertEquals((byte) 0x8D, "Ť".getBytes(Charset.forName("windows-1250"))[0], "the fixture is real Windows-1250");
    }

    @Test
    void crlfAndLfProduceTheSameEntries() {
        String rows = HEADER + "\n"
                + "MÜLLER,Anna,V,LV,7,U16,5,10:00:15,2010,w,GER,\n"
                + "MEIER,Ben,V,LV,8,U16,5,10:00:30,2010,m,GER,\n";

        assertEquals(parseCsv(rows.replace("\n", "\r\n")).entries(), parseCsv(rows).entries());
        assertEquals(2, parseCsv(rows).entries().size());
    }

    @Test
    void readsAQuotedFieldContainingTheDelimiter() {
        StartListImport parsed = parseCsv(HEADER + "\r\n"
                + "MÜLLER,Anna,\"SC Test, Abteilung Ski\",LV,7,U16,5,10:00:15,2010,w,GER,\r\n");

        assertEquals("SC Test, Abteilung Ski", parsed.entries().getFirst().club());
    }

    @Test
    void toleratesARowThatEndsEarly() {
        StartListImport parsed = parseCsv(HEADER + "\r\nMÜLLER,Anna,V,LV,7,U16\r\n");

        assertEquals("7", parsed.entries().getFirst().bib());
        assertEquals("", parsed.entries().getFirst().startTime());
        assertFalse(parsed.entries().getFirst().hasStartTime());
    }

    @Test
    void rejectsAValueInAColumnWithoutAHeading() {
        StartListFormatException ex = assertThrows(StartListFormatException.class,
                () -> parseCsv(HEADER + "\r\nMÜLLER,Anna,V,LV,7,U16,5,10:00:15,2010,w,GER,extra\r\n"));

        assertTrue(ex.getMessage().contains("Zeile 2"), ex.getMessage());
    }

    @Test
    void rejectsAnUndeterminableDelimiter() {
        assertThrows(StartListFormatException.class,
                () -> parseCsv("Foo|Bar|Baz\r\n1|U16|10:00:00\r\n"));
    }

    @Test
    void rejectsAnUnknownColumn() {
        StartListFormatException ex = assertThrows(StartListFormatException.class,
                () -> parseCsv("StNr,Klasse,Lieblingsfarbe\r\n7,U16,blau\r\n"));

        assertTrue(ex.getMessage().contains("Lieblingsfarbe"), ex.getMessage());
    }

    @Test
    void rejectsAMissingRequiredColumn() {
        StartListFormatException ex = assertThrows(StartListFormatException.class,
                () -> parseCsv("StNr,Startzeit\r\n7,10:00:15\r\n"));

        assertTrue(ex.getMessage().contains("Klasse"), ex.getMessage());
    }

    @Test
    void acceptsAStartListWithoutStartTimes() {
        StartListImport parsed = parseCsv("StNr,Klasse\r\n7,U16\r\n8,U16\r\n");

        assertEquals(2, parsed.entries().size());
        assertFalse(parsed.entries().getFirst().hasStartTime());
    }

    @Test
    void rejectsAFileWithoutParticipants() {
        assertThrows(StartListFormatException.class, () -> parseCsv(HEADER + "\r\n"));
    }

    @Test
    void rejectsAnInvalidStartTime() {
        StartListFormatException ex = assertThrows(StartListFormatException.class,
                () -> parseCsv(HEADER + "\r\nM,A,V,LV,7,U16,5,25:00:00,2010,w,GER,\r\n"));

        assertTrue(ex.getMessage().contains("Zeile 2"), ex.getMessage());
        assertTrue(ex.getMessage().contains("Startzeit"), ex.getMessage());
    }

    @Test
    void rejectsAnEmptyBibOrClass() {
        assertThrows(StartListFormatException.class,
                () -> parseCsv(HEADER + "\r\nM,A,V,LV,,U16,5,10:00:15,2010,w,GER,\r\n"));
        assertThrows(StartListFormatException.class,
                () -> parseCsv(HEADER + "\r\nM,A,V,LV,7,,5,10:00:15,2010,w,GER,\r\n"));
    }

    // --- Start numbers stay text ---------------------------------------------------------------

    @Test
    void bibKeepsItsLeadingZeros() {
        StartListImport parsed = parseCsv("StNr,Klasse\r\n0012,U16\r\n12,U18\r\nA12,U20\r\n");

        assertEquals(List.of("0012", "12", "A12"),
                parsed.entries().stream().map(StartListEntry::bib).toList());
    }

    @Test
    void sameBibInTwoClassesIsAllowed() {
        StartListImport parsed = parseCsv("StNr,Klasse\r\n12,U16\r\n12,U18\r\n");

        assertEquals(2, parsed.entries().size());
        assertEquals(List.of("U16", "U18"),
                parsed.entries().stream().map(StartListEntry::className).toList());
    }

    @Test
    void duplicateBibInTheSameClassIsRejectedByTheCanonicalList() {
        StartListImport parsed = parseCsv("StNr,Klasse\r\n12,U16\r\n12,U16\r\n");

        StartListFormatException ex = assertThrows(StartListFormatException.class,
                () -> new CanonicalStartList(1, parsed.source(), parsed.sourceLabel(),
                        parsed.entries()));

        assertTrue(ex.getMessage().contains("12"), ex.getMessage());
        assertTrue(ex.getMessage().contains("U16"), ex.getMessage());
    }

    // --- Start time semantics ------------------------------------------------------------------

    @Test
    void startTimeStaysTheDeliveredTimeOfDay() {
        StartListImport parsed = parseCsv("StNr,Klasse,Startzeit\r\n7,U16,10:00:15\r\n"
                + "8,U16,23:59:59\r\n9,U16,9:30:00\r\n10,U16,10:00:15.7\r\n");

        assertEquals(List.of("10:00:15", "23:59:59", "9:30:00", "10:00:15.7"),
                parsed.entries().stream().map(StartListEntry::startTime).toList());
    }

    @Test
    void aFractionOfOnlyZerosIsDroppedAndARealTenthStays() {
        StartListImport parsed = parseCsv("StNr;Klasse;Startzeit\r\n1;U16;12:00:45.0\r\n"
                + "2;U16;12:00:46.00\r\n3;U16;12:00:47.3\r\n4;U16;12:00:48,0\r\n");

        assertEquals(List.of("12:00:45", "12:00:46", "12:00:47.3", "12:00:48"),
                parsed.entries().stream().map(StartListEntry::startTime).toList());
    }

    /**
     * #175: a start number with only n, a or d in the start protocol has that letter as its start
     * time in the export. The start time is unknown; any other text is still refused.
     */
    @Test
    void aStatusLetterInTheStartTimeColumnMeansNoStartTime() {
        StartListImport parsed = parseCsv("StNr;Klasse;Startzeit\r\n1;H21;12:00:45.0\r\n"
                + "2;H21;n\r\n3;H21;a\r\n4;H21;d\r\n");

        assertEquals(List.of("12:00:45", "", "", ""),
                parsed.entries().stream().map(StartListEntry::startTime).toList());
        for (String other : List.of("x", "N", "dns")) {
            assertThrows(StartListFormatException.class,
                    () -> parseCsv("StNr;Klasse;Startzeit\r\n1;H21;" + other + "\r\n"), other);
        }
    }

    /** #176: the WinLaufen export "aus Startliste für Livetiming" adds a column Kategorie. */
    @Test
    void theLivetimingExportIsRefusedWithTheNameOfTheRightExport() {
        StartListFormatException ex = assertThrows(StartListFormatException.class,
                () -> parseCsv("Name;Vorname;Verein;Verband;StNr;Klasse;Kategorie;Strecke;"
                        + "Startzeit;Jahrgang;Geschlecht;Nation;\r\n"
                        + "MUSTER;Leon;SV Test;TSV;1;Schüler U9 m;;2.5;10:00:00;2018;m;;\r\n"));

        assertTrue(ex.getMessage().startsWith("Unbekannte Spalte: Kategorie."), ex.getMessage());
        assertTrue(ex.getMessage().contains("„aus Startliste/Startboxenliste“"), ex.getMessage());
        assertTrue(ex.getMessage().contains("Wettkampfdatei"), ex.getMessage());
    }

    // --- Technique sprint (#189) ---------------------------------------------------------------

    /**
     * The export of a technique sprint as WinLaufen 21.0 writes it: four columns
     * {@code Startzeit Heat n} instead of {@code Startzeit}, unused heats with default times, a
     * recorded start time with hundredths.
     */
    private static final String HEATS = "Name;Vorname;Verein;Verband;StNr;Klasse;Strecke;"
            + "Startzeit Heat 1;Startzeit Heat 2;Startzeit Heat 3;Startzeit Heat 4;Jahrgang;"
            + "Geschlecht;Nation;\r\n"
            + "MUSTER;Max;SC Test;TSV;1;Herren 21;10.0;17:40:00.00;18:00:01.20;11:00:00;11:30:00;"
            + "2000;m;;\r\n"
            + "PROBE;Ole;SC Test;TSV;2;Herren 21;10.0;17:40:30;;11:00:30;11:30:30;1999;m;;\r\n";

    @Test
    void aTechniqueSprintExportKeepsTheStartTimesOfAllHeats() {
        List<StartListEntry> entries = parseCsv(HEATS).entries();

        assertEquals("17:40:00", entries.get(0).startTime(), "heat 1, a zero fraction dropped");
        assertEquals(List.of("17:40:00", "18:00:01.20", "11:00:00", "11:30:00"),
                entries.get(0).heatStartTimes());
        assertEquals(List.of("17:40:30", "", "11:00:30", "11:30:30"),
                entries.get(1).heatStartTimes(), "an empty value keeps its place");
        assertEquals(List.of(), entries.get(0).computed(), "taken over, not computed");
    }

    @Test
    void aTechniqueSprintExportAsXlsxReadsTheSame() {
        List<List<String>> rows = new ArrayList<>();
        for (String line : HEATS.split("\r\n")) {
            rows.add(List.of(line.split(";", -1)));
        }
        StartListImport parsed = StartListParser.parse(TestWorkbook.realShape(rows), "ts.xlsx");

        List<StartListEntry> csv = parseCsv(HEATS).entries();
        for (int index = 0; index < csv.size(); index++) {
            assertEquals(csv.get(index).startTime(), parsed.entries().get(index).startTime());
            assertEquals(csv.get(index).heatStartTimes(), parsed.entries().get(index).heatStartTimes());
        }
    }

    /** The real export of a fictive technique sprint, as TXT and XLSX ("aus Startliste/Startboxenliste"). */
    @Test
    void theWinLaufenTechniqueSprintExportIsAccepted() {
        for (String name : List.of("winlaufen21-techniksprint.txt", "winlaufen21-techniksprint.xlsx")) {
            List<StartListEntry> entries = StartListParser.parse(resource(name), name).entries();

            assertEquals(16, entries.size(), name);
            assertEquals("17:40:00", entries.getFirst().startTime(), name);
            assertEquals(List.of("17:40:00", "18:00:00", "11:00:00", "11:30:00"),
                    entries.getFirst().heatStartTimes(), name);
        }
    }

    /**
     * The export "für Livetiming" of a technique sprint has the heat columns too; it is still
     * refused for its column Kategorie (#176), now naming that column and not a heat.
     */
    @Test
    void theTechniqueSprintLivetimingExportIsRefusedForKategorieOnly() {
        StartListFormatException ex = assertThrows(StartListFormatException.class,
                () -> StartListParser.parse(resource("winlaufen21-techniksprint-livetiming.csv"),
                        "lt.csv"));
        assertTrue(ex.getMessage().startsWith("Unbekannte Spalte: Kategorie."), ex.getMessage());
    }

    @Test
    void anExportWithoutHeatsHasNoHeatStartTimes() {
        assertEquals(List.of(), parseCsv(HEADER + "\nMUSTER,Max,,,1,U16,,10:00:00,,,,\n")
                .entries().getFirst().heatStartTimes());
    }

    @Test
    void heatColumnsWithAGapOrNextToStartzeitAreRefused() {
        StartListFormatException gap = assertThrows(StartListFormatException.class,
                () -> parseCsv("StNr;Klasse;Startzeit Heat 1;Startzeit Heat 3;\r\n1;U16;10:00:00;11:00:00;\r\n"));
        assertTrue(gap.getMessage().contains("Startzeit Heat 2 fehlt"), gap.getMessage());

        StartListFormatException both = assertThrows(StartListFormatException.class,
                () -> parseCsv("StNr;Klasse;Startzeit;Startzeit Heat 1;\r\n1;U16;10:00:00;10:00:00;\r\n"));
        assertTrue(both.getMessage().contains("Startzeit neben"), both.getMessage());

        StartListFormatException fifth = assertThrows(StartListFormatException.class,
                () -> parseCsv("StNr;Klasse;Startzeit Heat 5;\r\n1;U16;10:00:00;\r\n"));
        assertTrue(fifth.getMessage().startsWith("Unbekannte Spalte: Startzeit Heat 5"),
                fifth.getMessage());
    }

    @Test
    void anInvalidHeatStartTimeIsRefusedWithItsLine() {
        StartListFormatException ex = assertThrows(StartListFormatException.class,
                () -> parseCsv("StNr;Klasse;Startzeit Heat 1;Startzeit Heat 2;\r\n1;U16;10:00:00;1:00;\r\n"));
        assertTrue(ex.getMessage().startsWith("Zeile 2: Startzeit ohne Stunden"), ex.getMessage());
    }

    /** #175: WinLaufen writes a start time recorded in the start protocol with a tenth. */
    @Test
    void recordedStartTimesFromAWinLaufenExportCarryWholeSeconds() {
        List<String> times = StartListParser.parse(resource("winlaufen21-erfasste-startzeiten.csv"),
                "f4b.csv").entries().stream().map(StartListEntry::startTime).toList();

        assertEquals(18, times.size());
        assertEquals("12:00:45", times.getFirst());
        assertTrue(times.stream().allMatch(time -> time.matches("\\d{2}:\\d{2}:\\d{2}")),
                times.toString());
    }

    /**
     * #174: after midnight the WinLaufen export writes 00:01:00 as {@code 1:00}. It must never
     * become a morning time; the import is refused and names the competition file.
     */
    @Test
    void aWinLaufenExportAfterMidnightIsRefusedInsteadOfReadAsMorningTimes() {
        StartListFormatException ex = assertThrows(StartListFormatException.class,
                () -> StartListParser.parse(resource("winlaufen21-nach-mitternacht.csv"),
                        "fmid.csv"));

        assertTrue(ex.getMessage().startsWith("Zeile 2: Startzeit ohne Stunden oder Sekunden: 1:00"),
                ex.getMessage());
        assertTrue(ex.getMessage().contains("Wettkampfdatei"), ex.getMessage());
    }

    @Test
    void everyShortenedFormIsRefused() {
        for (String time : List.of("30", "1:00", "10:30", "44:30", "0:00")) {
            StartListFormatException ex = assertThrows(StartListFormatException.class,
                    () -> parseCsv("StNr;Klasse;Startzeit\r\n1;H21;23:59:30\r\n2;H21;" + time
                            + "\r\n"), time);

            assertTrue(ex.getMessage().startsWith("Zeile 3: Startzeit ohne Stunden oder Sekunden: "
                    + time + "."), ex.getMessage());
        }
    }

    private static byte[] resource(String name) {
        try (java.io.InputStream input =
                     StartListParserTest.class.getResourceAsStream("/startlist/" + name)) {
            if (input == null) {
                throw new IllegalStateException("Testdatei fehlt: " + name);
            }
            return input.readAllBytes();
        } catch (java.io.IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
    }

    @Test
    void startTimeIsNeverModelledAsAnInstantOrADate() {
        for (RecordComponent component : StartListEntry.class.getRecordComponents()) {
            if (component.getName().equals("members")) {
                continue; // the team members of #74, checked below
            }
            if (component.getName().equals("computed")) {
                assertEquals(List.class, component.getType(), "#158: names of computed fields");
                continue;
            }
            if (component.getName().equals("heatStartTimes")) {
                // #189: a list of start times as text, one per heat
                assertEquals("java.util.List<java.lang.String>",
                        component.getGenericType().getTypeName(), "#189: heat start times");
                continue;
            }
            assertEquals(String.class, component.getType(),
                    "a start list entry carries only source text, but " + component.getName()
                            + " is " + component.getType()
                            + "; a start time is a WinLaufen time of day, not a UTC instant");
        }
        // A member carries its column group number and otherwise only source text.
        for (RecordComponent component : StartListMember.class.getRecordComponents()) {
            assertEquals(component.getName().equals("position") ? int.class : String.class,
                    component.getType(), component.getName());
        }
    }

    @Test
    void rejectsAnHourBeyondTheDay() {
        assertFalse(StartListEntry.isValidStartTime("24:00:00"));
        assertFalse(StartListEntry.isValidStartTime("10:60:00"));
        assertFalse(StartListEntry.isValidStartTime("2026-09-09T10:00:15Z"));
        assertFalse(StartListEntry.isValidStartTime("0:00"));
        assertFalse(StartListEntry.isValidStartTime("10:30"));
        assertTrue(StartListEntry.isValidStartTime("0:00:30"));
        assertTrue(StartListEntry.isValidStartTime("23:59:59,9"));
    }

    // --- No invented identity ------------------------------------------------------------------

    @Test
    void noParticipantIdentifierIsDerived() {
        for (RecordComponent component : StartListEntry.class.getRecordComponents()) {
            String name = component.getName().toLowerCase(Locale.ROOT);
            assertFalse(name.equals("id") || name.endsWith("id") || name.contains("uuid")
                            || name.contains("index") || name.contains("row"),
                    "the source supplies no participant identifier, so none may be modelled: "
                            + component.getName());
        }
    }

    @Test
    void theSameParticipantIsEqualRegardlessOfItsRowPosition() {
        String first = "StNr,Klasse,Startzeit\r\n7,U16,10:00:15\r\n8,U16,10:00:30\r\n";
        String second = "StNr,Klasse,Startzeit\r\n8,U16,10:00:30\r\n7,U16,10:00:15\r\n";

        assertEquals(parseCsv(first).entries().getFirst(), parseCsv(second).entries().getLast());
    }

    @Test
    void reorderedRowsProduceTheSameEntryData() {
        String first = HEADER + "\r\n"
                + "MÜLLER,Anna,V,LV,7,U16,5,10:00:15,2010,w,GER,\r\n"
                + "MEIER,Ben,V,LV,8,U16,5,10:00:30,2008,m,AUT,\r\n";
        String second = HEADER + "\r\n"
                + "MEIER,Ben,V,LV,8,U16,5,10:00:30,2008,m,AUT,\r\n"
                + "MÜLLER,Anna,V,LV,7,U16,5,10:00:15,2010,w,GER,\r\n";

        assertEquals(Set.copyOf(parseCsv(first).entries()), Set.copyOf(parseCsv(second).entries()));
    }

    // --- XLSX ----------------------------------------------------------------------------------

    private static final List<List<String>> SHEET = List.of(
            List.of("Name", "Vorname", "Verein", "Verband", "StNr", "Klasse", "Strecke",
                    "Startzeit", "Jahrgang", "Geschlecht", "Nation"),
            List.of("BÖRNER", "Alwin", "Blau Weiß Zwenkau", "SBW", "5", "Schüler U12 m", "0.8",
                    "10:01:00", "2015", "M", "GER"));

    @Test
    void readsAWorkbookInTheShapeOfARealExport() {
        StartListImport parsed = StartListParser.parse(TestWorkbook.realShape(SHEET),
                "01_Einzelstart_15s.xlsx");

        assertEquals(StartListSource.IMPORT_XLSX, parsed.source());
        assertEquals("01_Einzelstart_15s.xlsx", parsed.sourceLabel());
        assertEquals("XLSX", parsed.encoding(), "#38: the import result names the format");
        StartListEntry entry = parsed.entries().getFirst();
        assertEquals("5", entry.bib());
        assertEquals("Schüler U12 m", entry.className());
        assertEquals("10:01:00", entry.startTime());
        assertEquals("Blau Weiß Zwenkau", entry.club());
        assertEquals("0.8", entry.course());
    }

    @Test
    void readsSharedAndInlineStringCells() {
        for (TestWorkbook.Cells cells : TestWorkbook.Cells.values()) {
            byte[] workbook = TestWorkbook.build(SHEET, cells, true, "x:");

            StartListEntry entry = StartListParser.parse(workbook, "s.xlsx").entries().getFirst();

            assertEquals("Blau Weiß Zwenkau", entry.club(), "cell style " + cells);
            assertEquals("5", entry.bib(), "cell style " + cells);
        }
    }

    @Test
    void readsAWorkbookWithoutANamespacePrefixAndARelativeTarget() {
        byte[] workbook = TestWorkbook.build(SHEET, TestWorkbook.Cells.STR, false, "");

        assertEquals("5", StartListParser.parse(workbook, "s.xlsx").entries().getFirst().bib());
    }

    @Test
    void xlsxAndCsvOfTheSameDataAgreeOnEveryField() {
        String csv = "Name,Vorname,Verein,Verband,StNr,Klasse,Strecke,Startzeit,Jahrgang,"
                + "Geschlecht,Nation\r\nBÖRNER,Alwin,Blau Weiß Zwenkau,SBW,5,Schüler U12 m,0.8,"
                + "10:01:00,2015,M,GER\r\n";

        assertEquals(parseCsv(csv).entries(),
                StartListParser.parse(TestWorkbook.realShape(SHEET), "s.xlsx").entries());
    }

    /** #172: WinLaufen 21.0 writes start number and year of birth as numeric cells. */
    @Test
    void aWholeNumberCellLosesItsZeroFractionAndOtherNumbersStay() {
        List<List<String>> sheet = List.of(
                List.of("StNr", "Klasse", "Jahrgang", "Strecke"),
                List.of("1.0", "U9", "2018.0", "2.5"),
                List.of("12.00", "U9", "2017", "10.0"));

        List<StartListEntry> entries =
                StartListParser.parse(TestWorkbook.realShape(sheet), "s.xlsx").entries();

        assertEquals(List.of("1", "12"), entries.stream().map(StartListEntry::bib).toList());
        assertEquals(List.of("2018", "2017"),
                entries.stream().map(StartListEntry::birthYear).toList());
        assertEquals(List.of("2.5", "10"), entries.stream().map(StartListEntry::course).toList());
    }

    /** #172: the XLSX and the CSV export of the same competition give the same entries. */
    @Test
    void aWinLaufenXlsxExportMatchesItsCsvExport() {
        List<StartListEntry> xlsx = StartListParser.parse(resource("winlaufen21-einzelstart.xlsx"),
                "f1b.xlsx").entries();
        List<StartListEntry> csv = StartListParser.parse(resource("winlaufen21-einzelstart.csv"),
                "f1b.csv").entries();

        assertEquals(168, xlsx.size());
        assertEquals("1", xlsx.getFirst().bib());
        assertEquals("2018", xlsx.getFirst().birthYear());
        assertEquals(csv, xlsx);
    }

    @Test
    void rejectsLegacyXls() {
        StartListFormatException ex = assertThrows(StartListFormatException.class,
                () -> StartListParser.parse(new byte[] {1, 2, 3}, "startliste.xls"));

        assertTrue(ex.getMessage().contains(".xls"), ex.getMessage());
    }

    @Test
    void rejectsAnUnsupportedExtensionAndAMissingName() {
        assertThrows(StartListFormatException.class,
                () -> StartListParser.parse(new byte[] {1}, "startliste.pdf"));
        assertThrows(StartListFormatException.class,
                () -> StartListParser.parse(new byte[] {1}, ""));
    }

    @Test
    void rejectsAnXlsxThatIsNotAZip() {
        assertThrows(StartListFormatException.class,
                () -> StartListParser.parse("kein Zip".getBytes(StandardCharsets.UTF_8), "s.xlsx"));
    }

    @Test
    void rejectsEmptyAndOversizedInput() {
        assertThrows(StartListFormatException.class,
                () -> StartListParser.parse(new byte[0], "s.csv"));
        byte[] huge = new byte[StartListParser.MAX_INPUT_BYTES + 1];
        Arrays.fill(huge, (byte) 'a');
        assertThrows(StartListFormatException.class, () -> StartListParser.parse(huge, "s.csv"));
    }
}
