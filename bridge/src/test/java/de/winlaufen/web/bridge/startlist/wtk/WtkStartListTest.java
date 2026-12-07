package de.winlaufen.web.bridge.startlist.wtk;

import de.winlaufen.web.bridge.startlist.StartListEntry;
import de.winlaufen.web.bridge.startlist.StartListImport;
import de.winlaufen.web.bridge.startlist.StartListParser;
import de.winlaufen.web.bridge.startlist.StartListSource;
import de.winlaufen.web.contract.StartListMember;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.Vector;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * #158: the start list built from a competition file equals WinLaufen's own export, row by row.
 *
 * <p>Every case is a fictive competition file saved by WinLaufen 21 (WinLaufen 20 for none of
 * them; the layout is the same) together with the start list WinLaufen exported from the same
 * state ("aus Startliste/Startboxenliste", for {@code R10_0} "für Livetiming"). The cases cover
 * each verified rule; the table in {@code docs/WINLAUFEN_PROTOCOL.md} names what each one shows.
 * A row the export shows without a class is not taken over (the start list requires a class).
 */
class WtkStartListTest {

    private static final Charset EXPORT = Charset.forName("windows-1252");

    @ParameterizedTest
    @ValueSource(strings = {
            // start times from the start area
            "R01", "R02", "R03", "R03b", "R03c", "R04", "R05", "R06", "R07", "R08", "R09a",
            "R09b", "R12", "R13", "R14",
            // relays
            "R15_0", "R15a", "R15b",
            // pursuit
            "R10", "R10_0", "J0b", "J1", "J2b", "J3", "J3a", "J4", "J5", "J6", "J6c", "J7", "J8",
            "J10", "J11", "J11b", "J12",
            // #173: series of three, the middle one open when saved (a pursuit)
            "S3w2",
            // #175: start times recorded in the start protocol (Gundersen); of two times the
            // first line counts; a status after a time changes nothing; hundredths as recorded
            "G1", "G1zeit", "G1doppelt", "G1hundertstel",
            // #175 in a pursuit of a series
            "G2",
            // #219: every participant field filled (nation, FIS code, special characters)
            "A_Einzelstart", "A_Massenstart", "A_Jagdstart", "A_Staffel"})
    void equalsWinLaufenExport(String name) throws IOException {
        StartListImport parsed = StartListParser.parse(resource(name + ".wtk"), name + ".wtk");
        assertEquals(StartListSource.IMPORT_WTK, parsed.source());
        Map<String, StartListEntry> actual = new LinkedHashMap<>();
        parsed.entries().forEach(entry -> actual.put(entry.bib(), entry));

        List<Map<String, String>> rows = export(name);
        TreeSet<String> expectedBibs = new TreeSet<>();
        for (Map<String, String> row : rows) {
            String bib = row.get("StNr");
            if (row.get("Klasse").isEmpty()) {
                assertTrue(!actual.containsKey(bib), name + ": StNr " + bib + " ohne Klasse");
                continue;
            }
            expectedBibs.add(bib);
            StartListEntry entry = actual.get(bib);
            assertNotNull(entry, name + ": StNr " + bib + " fehlt");
            String where = name + " StNr " + bib;
            assertEquals(row.get("Klasse"), entry.className(), where + " Klasse");
            assertEquals(withoutZeroFraction(row.get("Startzeit")),
                    withoutZeroFraction(entry.startTime()), where + " Startzeit");
            assertEquals(row.get("Strecke"), entry.course(), where + " Strecke");
            assertEquals(row.get("Verband"), entry.association(), where + " Verband");
            if (row.containsKey("Vorname 1")) {
                assertEquals(row.get("Name"), entry.teamName(), where + " Mannschaft");
                assertEquals(members(row), entry.members(), where + " Mitglieder");
            } else {
                assertEquals(row.get("Name"), entry.lastName(), where + " Name");
                assertEquals(row.get("Vorname"), entry.firstName(), where + " Vorname");
                assertEquals(row.get("Verein"), entry.club(), where + " Verein");
                assertEquals(row.get("Jahrgang"), entry.birthYear(), where + " Jahrgang");
                assertEquals(row.get("Geschlecht"), entry.gender(), where + " Geschlecht");
                assertEquals(row.get("Nation"), entry.nation(), where + " Nation");
            }
            assertTrue(entry.computed().contains("className"), where);
            // #189: [21] is in every file, but only a technique sprint has heats
            assertEquals(List.of(), entry.heatStartTimes(), where + " Heats");
            assertTrue(!entry.computed().contains("heatStartTimes"), where);
            if (name.startsWith("G1")) {
                // #175: every start time was recorded in the protocol and is taken over
                assertTrue(!entry.computed().contains("startTime"), where);
            } else if (!name.startsWith("G")) {
                assertEquals(!entry.startTime().isEmpty(), entry.computed().contains("startTime"),
                        where);
            }
        }
        assertEquals(expectedBibs, new TreeSet<>(actual.keySet()), name + ": Startnummern");
    }

    /**
     * #173: a series of three competitions saved with the last one open. Its start list is a
     * pursuit that refers to another pursuit, a case without verified rule, so start times stay
     * empty; the participants and classes are those of the open competition, not of another one.
     */
    @org.junit.jupiter.api.Test
    void readsTheOpenCompetitionOfASeries() throws IOException {
        StartListImport parsed = StartListParser.parse(resource("S3w3.wtk"), "S3w3.wtk");
        Map<String, StartListEntry> actual = new LinkedHashMap<>();
        parsed.entries().forEach(entry -> actual.put(entry.bib(), entry));
        TreeSet<String> expectedBibs = new TreeSet<>();
        for (Map<String, String> row : export("S3w3")) {
            String bib = row.get("StNr");
            expectedBibs.add(bib);
            StartListEntry entry = actual.get(bib);
            assertNotNull(entry, "StNr " + bib);
            assertEquals(row.get("Klasse"), entry.className(), "StNr " + bib);
            assertEquals(row.get("Name"), entry.lastName(), "StNr " + bib);
        }
        assertEquals(expectedBibs, new TreeSet<>(actual.keySet()));
    }

    /**
     * #175: a start number with only a status ({@code n}, {@code a}, {@code d}) in the start
     * protocol has no start time. WinLaufen exports the status in the column of the start time;
     * the start list leaves it empty instead of falling back to the planned time.
     */
    @org.junit.jupiter.api.Test
    void aStatusInTheStartProtocolLeavesTheStartTimeEmpty() throws IOException {
        StartListImport parsed = StartListParser.parse(resource("G1status.wtk"), "G1status.wtk");
        Map<String, StartListEntry> actual = new LinkedHashMap<>();
        parsed.entries().forEach(entry -> actual.put(entry.bib(), entry));
        int statuses = 0;
        for (Map<String, String> row : export("G1status")) {
            StartListEntry entry = actual.get(row.get("StNr"));
            assertNotNull(entry, row.get("StNr"));
            String exported = row.get("Startzeit");
            if (List.of("n", "a", "d").contains(exported)) {
                statuses++;
                assertEquals("", entry.startTime(), "StNr " + entry.bib());
                assertTrue(!entry.computed().contains("startTime"), "StNr " + entry.bib());
            } else {
                assertEquals(withoutZeroFraction(exported), withoutZeroFraction(entry.startTime()),
                        "StNr " + entry.bib());
            }
        }
        assertEquals(3, statuses);
    }

    /**
     * #189: a technique sprint saved by WinLaufen 21.0 after the draw ({@code TS1}) and after both
     * heats ({@code TS3}), each with its export. The export has {@code Startzeit Heat 1} to
     * {@code 4} instead of {@code Startzeit}; heats 3 and 4 were not used and carry the default
     * times, which are kept. No start time was recorded, so all of them are planned.
     */
    @ParameterizedTest
    @ValueSource(strings = {"TS1", "TS3", "A_Techniksprint"})
    void aTechniqueSprintEqualsWinLaufenExportInEveryHeat(String name) throws IOException {
        StartListImport parsed = StartListParser.parse(resource(name + ".wtk"), name + ".wtk");
        Map<String, StartListEntry> actual = new LinkedHashMap<>();
        parsed.entries().forEach(entry -> actual.put(entry.bib(), entry));

        List<Map<String, String>> rows = export(name);
        assertEquals(16, rows.size());
        for (Map<String, String> row : rows) {
            StartListEntry entry = actual.get(row.get("StNr"));
            String where = name + " StNr " + row.get("StNr");
            assertNotNull(entry, where);
            assertEquals(row.get("Klasse"), entry.className(), where);
            assertEquals(row.get("Startzeit Heat 1"), entry.startTime(), where + " Startzeit");
            List<String> heats = new ArrayList<>();
            for (int heat = 1; heat <= 4; heat++) {
                heats.add(row.get("Startzeit Heat " + heat));
            }
            assertEquals(heats, entry.heatStartTimes(), where + " Heats");
            assertTrue(entry.computed().containsAll(List.of("startTime", "heatStartTimes")), where);
        }
        assertEquals(rows.size(), actual.size());
    }

    /**
     * #189: a competition with heats, a technique sprint or alpine forms. Built from the
     * single-start case R01 with what WinLaufen 21.0 stores for both: the competition type, the first starts of heats 2 to 4 per start area in
     * {@code [21]} and a start protocol with the heat in its fourth column, one line per start
     * number and heat. Planned heat start times follow the rule of {@code startTime} from the
     * first start of the heat; a recorded one replaces it in its heat only.
     */
    @ParameterizedTest
    @ValueSource(strings = {"Techniksprint", "Alpine Fahrformen", "Target Sprint"})
    void aCompetitionWithHeatsHasTheStartTimesOfAllHeats(String type) throws Exception {
        List<Object> objects = objects(resource("R01.wtk"));
        @SuppressWarnings("unchecked")
        Vector<Object> types = (Vector<Object>) objects.get(3);
        types.set(0, type);
        for (Object area : (Vector<?>) ((Vector<?>) objects.get(11)).get(0)) {
            @SuppressWarnings("unchecked")
            Vector<Object> row = (Vector<Object>) area;
            row.set(21, new String[] {"11:30:00", "12:00:00", "12:30:00"});
        }
        Object[] startProtocol = (Object[]) ((Vector<?>) objects.get(5)).get(0);
        startProtocol[0] = new Vector<>(List.of(
                new Vector<>(List.of("1", "2", "1", "", "4")),
                new Vector<>(List.of("11:00:05.50", "11:00:21.00", "11:30:02.25", "11:30:50.00", "n")),
                new Vector<>(List.of("", "", "", "", "")),
                new Vector<>(List.of("1", "1", "2", "2", "2"))));

        StartListImport parsed = StartListParser.parse(wtk(objects), "TS.wtk");
        Map<String, StartListEntry> actual = new LinkedHashMap<>();
        parsed.entries().forEach(entry -> actual.put(entry.bib(), entry));
        Map<String, String> exported = new LinkedHashMap<>();
        export("R01").forEach(row -> exported.put(row.get("StNr"), row.get("Startzeit")));
        assertEquals("11:00:00", exported.get("1"), "the fixture: area start 11:00:00, 20 s");
        assertEquals("11:00:40", exported.get("3"));

        StartListEntry first = actual.get("1");
        assertEquals("11:00:05.50", first.startTime(), "recorded in heat 1");
        assertEquals(List.of("11:00:05.50", "11:30:02.25", "12:00:00", "12:30:00"),
                first.heatStartTimes());
        assertEquals("11:00:21", actual.get("2").startTime());
        assertEquals(List.of("11:00:21", "11:30:20", "12:00:20", "12:30:20"),
                actual.get("2").heatStartTimes(), "heat 2 of StNr 1 is not the one of StNr 2");
        StartListEntry third = actual.get("3");
        assertEquals(exported.get("3"), third.startTime(), "planned, as before");
        assertEquals(List.of("11:00:40", "11:30:40", "12:00:40", "12:30:40"),
                third.heatStartTimes());
        assertTrue(third.computed().containsAll(List.of("startTime", "heatStartTimes")));
        assertEquals(exported.get("4"), actual.get("4").startTime(),
                "a status in heat 2 does not touch heat 1");
        assertEquals("", actual.get("4").heatStartTimes().get(1), "a status only: no start time");
        assertEquals(java.util.Set.of(0, 1), parsed.recordedHeats(),
                "#199: heats with a recorded start time have taken place and are released");
    }

    /** The nation is {@code [24][13]}; {@code [8]} is the FIS code and stays out of the start list. */
    @Test
    void theNationIsNotTheFisCode() throws Exception {
        List<Object> objects = objects(resource("R01.wtk"));
        int code = 9900001;
        for (Object item : (Vector<?>) objects.get(24)) {
            @SuppressWarnings("unchecked")
            Vector<Object> person = (Vector<Object>) item;
            person.set(8, Integer.toString(code++));
            person.set(WtkStartList.NATION, "GER");
        }

        StartListImport parsed = StartListParser.parse(wtk(objects), "R01.wtk");

        assertFalse(parsed.entries().isEmpty());
        parsed.entries().forEach(entry -> assertEquals("GER", entry.nation(), "StNr " + entry.bib()));
    }

    /** The top-level objects of a fictive test file, for building a variant of it. */
    private static List<Object> objects(byte[] data) throws Exception {
        List<Object> objects = new ArrayList<>();
        try (ObjectInputStream input = new ObjectInputStream(
                new GZIPInputStream(new ByteArrayInputStream(data)))) {
            while (true) {
                try {
                    objects.add(input.readObject());
                } catch (EOFException end) {
                    return objects;
                }
            }
        }
    }

    private static byte[] wtk(List<Object> objects) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream output = new ObjectOutputStream(new GZIPOutputStream(bytes))) {
            for (Object object : objects) {
                output.writeObject(object);
            }
        }
        return bytes.toByteArray();
    }

    /** Draw by categories without any category: WinLaufen shows no class, nothing is taken over. */
    @org.junit.jupiter.api.Test
    void rejectsFileWithoutAnyClass() throws IOException {
        byte[] data = resource("R09c.wtk");
        var error = org.junit.jupiter.api.Assertions.assertThrows(
                de.winlaufen.web.bridge.startlist.StartListFormatException.class,
                () -> StartListParser.parse(data, "R09c.wtk"));
        assertTrue(error.getMessage().contains("ohne passende Klasse"), error.getMessage());
    }

    @org.junit.jupiter.api.Test
    void rejectsOtherFiles() {
        var error = org.junit.jupiter.api.Assertions.assertThrows(
                de.winlaufen.web.bridge.startlist.StartListFormatException.class,
                () -> StartListParser.parse("StNr;Klasse".getBytes(), "liste.wtk"));
        assertTrue(error.getMessage().contains(".wtk"), error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"R13"})
    void reportsParticipantsWithoutClass(String name) throws IOException {
        StartListImport parsed = StartListParser.parse(resource(name + ".wtk"), name + ".wtk");
        assertEquals(1, parsed.notes().size());
        assertTrue(parsed.notes().getFirst().contains("ohne passende Klasse"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Ausschreibung_voll"})
    void passesTenderDataOnCompletely(String name) throws IOException {
        var info = StartListParser.parse(resource(name + ".wtk"), name + ".wtk").competitionInfo();
        assertEquals("2027", info.season());
        assertEquals(7, info.listHeads().size());
        var start = info.listHeads().get(1);
        assertEquals("Startliste", start.list());
        assertEquals("T-Veranstalter", start.organizer());
        assertEquals("T-Verband", start.association());
        assertEquals("T-Wettkampftitel", start.title());
        assertEquals("T-Veranstaltungsort", start.place());
        assertEquals("21.11.2031", start.date());
        assertEquals("T-Datumszeile2 22.11.2031", start.dateLine2());
        assertEquals("Endergebnisse", info.listHeads().get(2).listName());
        assertEquals("", info.listHeads().get(0).organizer());
        assertEquals("T-Richtigkeit", info.correctnessName());
        assertEquals("23.11.2031", info.receiptDate());
        assertEquals(12, info.officials().size());
        assertEquals("JURY", info.officials().getFirst().label());
        assertEquals("T-KG-W01", info.officials().getFirst().value());
        assertEquals("T-KG-Bez12", info.officials().get(11).label());
        assertEquals(12, info.technical().size());
        assertEquals("T-TD-W12", info.technical().get(11).value());
        assertEquals(12, info.competitionData().size());
        assertEquals("Wettkampfbeginn:", info.competitionData().getFirst().label());
        assertEquals(12, info.other().size());
        assertEquals("T-SD-W12", info.other().get(11).value());
        assertEquals(6, info.logos().size());
        assertEquals("header1", info.logos().getFirst().slot());
        assertEquals("T-Pfad-1.png", info.logos().getFirst().fileName());
        assertEquals("T-Pfad-5.png", info.logos().get(4).fileName());
        assertEquals("T-Pfad-6.png", info.logos().get(5).fileName());
        assertEquals("T-XML-Sector", info.xmlHeader().sector());
        assertEquals("2032", info.xmlHeader().season());
        assertEquals("T-XML-Place", info.xmlHeader().place());
        assertEquals(12, info.xmlHeader().extra().size());
        assertEquals("T-FIS-EventName", info.fisLive().eventName());
        assertEquals(List.of("T-FIS-Frei1", "T-FIS-Frei2", "T-FIS-Frei3", "T-FIS-Frei4",
                "T-FIS-Frei5"), info.fisLive().free());
        assertEquals("101.5", info.fisLive().distanceKm());
        assertEquals("pwd", info.fisLive().snowCondition());
        assertEquals("105", info.fisLive().humidity());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Ausschreibung_leer"})
    void emptyTenderDataAreEmptyNotMissing(String name) throws IOException {
        var info = StartListParser.parse(resource(name + ".wtk"), name + ".wtk").competitionInfo();
        assertEquals("", info.listHeads().get(1).title());
        assertEquals("", info.correctnessName());
        assertEquals("", info.receiptDate());
        assertEquals(List.of(), info.logos());
        assertEquals("CC", info.xmlHeader().sector());
        assertEquals("", info.fisLive().eventName());
    }

    private static List<StartListMember> members(Map<String, String> row) {
        List<StartListMember> members = new ArrayList<>();
        for (int position = 1; row.containsKey("Vorname " + position); position++) {
            String first = row.get("Vorname " + position);
            String last = row.get("Name " + position);
            String club = row.get("Verein " + position);
            if (!first.isEmpty() || !last.isEmpty() || !club.isEmpty()) {
                members.add(new StartListMember(position, first, last, club));
            }
        }
        return members;
    }

    /** A start time without a fraction of only zeros: {@code 12:00:45.0} is {@code 12:00:45}. */
    private static String withoutZeroFraction(String time) {
        return time.replaceFirst("\\.0+$", "");
    }

    /** The export as rows of column → value; the trailing separator adds no column. */
    private static List<Map<String, String>> export(String name) throws IOException {
        String[] lines = new String(resource(name + ".csv"), EXPORT).split("\r?\n");
        String[] header = lines[0].split(";", -1);
        List<Map<String, String>> rows = new ArrayList<>();
        for (int index = 1; index < lines.length; index++) {
            if (lines[index].isBlank()) {
                continue;
            }
            String[] values = lines[index].split(";", -1);
            Map<String, String> row = new LinkedHashMap<>();
            for (int column = 0; column < header.length; column++) {
                if (!header[column].isEmpty()) {
                    row.put(header[column], column < values.length ? values[column].strip() : "");
                }
            }
            rows.add(row);
        }
        return rows;
    }

    private static byte[] resource(String name) throws IOException {
        try (InputStream input = WtkStartListTest.class.getResourceAsStream("/wtk/" + name)) {
            assertNotNull(input, name);
            return input.readAllBytes();
        }
    }
}
