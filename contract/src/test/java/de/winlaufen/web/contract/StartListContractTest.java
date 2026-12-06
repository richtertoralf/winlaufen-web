package de.winlaufen.web.contract;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The start-list publication as it goes over the wire.
 *
 * <p>The message is its own type next to the snapshot, so these tests pin both that a real list
 * survives the round trip unchanged and that an absent list is expressible at all — a live server
 * must be able to learn that its bridge has no start list.
 */
class StartListContractTest {

    private static StartListRow row(String bib, String className) {
        return new StartListRow(bib, className, "10:00:15", "MÜLLER", "Anna", "SV Größenhain",
                "SVSAC", "5.0", "2010", "w", "GER");
    }

    private static StartListEnvelope envelope(List<StartListRow> rows) {
        return new StartListEnvelope("local", "stream-a", rows.isEmpty() ? 0 : 4, "IMPORT_CSV",
                "Startliste.csv", rows);
    }

    // --- Round trip ----------------------------------------------------------------------------

    @Test
    void everyFieldSurvivesTheRoundTripUnchanged() throws Exception {
        StartListRow row = new StartListRow("0012", "Schüler U12 m", "10:00:15.7", "VOBORNÍKOVÁ",
                "Tereza", "SKP Kornspitz Jablonec", "Český svaz biatlonu", "0.8", "2000", "w",
                "CZE");

        StartListEnvelope back = ContractJson.readStartList(
                ContractJson.startList(envelope(List.of(row))));

        assertEquals(row, back.entries().getFirst());
        assertEquals("startlist", back.type());
        assertEquals(SnapshotEnvelope.SCHEMA_VERSION, back.schemaVersion());
        assertEquals("local", back.channelId());
        assertEquals("stream-a", back.streamId());
        assertEquals(4, back.generation());
        assertEquals("IMPORT_CSV", back.source());
        assertEquals("Startliste.csv", back.sourceLabel());
        assertTrue(back.present());
    }

    /** #158: an export alone keeps the wire form of before, so an older live server reads it. */
    @Test
    void anExportAloneHasNoNewFieldsOnTheWire() {
        String json = ContractJson.startList(envelope(List.of(row("1", "U16"))));

        assertFalse(json.contains("sources"), json);
        assertFalse(json.contains("competitionInfo"), json);
        assertFalse(json.contains("computed"), json);
    }

    /** #158: sources, computed fields and tender data survive the round trip. */
    @Test
    void competitionFileFieldsSurviveTheRoundTrip() throws Exception {
        CompetitionInfo info = new CompetitionInfo("2032", "Langlauf",
                List.of(new CompetitionInfo.ListHead("Startliste", "Startliste", "", "", "Titel",
                        "Ort", "21.11.2031", "")),
                "", null, List.of(new CompetitionInfo.LabeledValue("JURY", "Max Muster")), List.of(),
                List.of(), List.of(), List.of(new CompetitionInfo.Logo("header1", "logo.png")),
                new CompetitionInfo.XmlHeader("CC", "", "2032", "", "GER", "", "", "", "", "", "",
                        "", List.of()),
                null);
        StartListRow row = new StartListRow("1", "Herren 21", "11:00:13", "MUSTER", "Max", "", "",
                "10.0", "2000", "m", "", "", List.of(), List.of("className", "startTime"));
        StartListEnvelope value = new StartListEnvelope("local", "stream-a", 2, "IMPORT_WTK",
                "Serie.wtk", List.of(row),
                List.of(new StartListSourceInfo("IMPORT_WTK", "Serie.wtk", "2031-11-21T08:00:01Z")),
                info);

        StartListEnvelope back = ContractJson.readStartList(ContractJson.startList(value));

        assertEquals(value, back);
        assertEquals(null, back.competitionInfo().receiptDate(), "not found stays null");
        assertEquals("", back.competitionInfo().correctnessName(), "empty stays empty");
    }

    @Test
    void anUnknownComputedFieldIsRejected() {
        StartListRow row = new StartListRow("1", "U16", "", "", "", "", "", "", "", "", "", "",
                List.of(), List.of("lastName"));

        assertThrows(ContractViolationException.class,
                () -> ContractJson.startList(envelope(List.of(row))));
    }

    @Test
    void aLogoKeepsToTheKnownSlots() {
        CompetitionInfo info = new CompetitionInfo(null, null, null, null, null, null, null, null,
                null, List.of(new CompetitionInfo.Logo("C:\\Users", "x.png")), null, null);
        StartListEnvelope value = new StartListEnvelope("local", "stream-a", 1, "IMPORT_WTK",
                "Serie.wtk", List.of(row("1", "U16")), null, info);

        assertThrows(ContractViolationException.class, () -> ContractJson.startList(value));
    }

    @Test
    void aBibKeepsItsTextAndIsNeverANumber() throws Exception {
        List<StartListRow> rows = List.of(row("0012", "U16"), row("12", "U18"), row("A12", "U20"));

        StartListEnvelope back = ContractJson.readStartList(
                ContractJson.startList(envelope(rows)));

        assertEquals(List.of("0012", "12", "A12"),
                back.entries().stream().map(StartListRow::bib).toList());
    }

    @Test
    void theOrderOfTheEntriesIsPreserved() throws Exception {
        List<StartListRow> rows = List.of(row("7", "U18"), row("3", "U16"), row("9", "U18"));

        StartListEnvelope back = ContractJson.readStartList(
                ContractJson.startList(envelope(rows)));

        assertEquals(List.of("7", "3", "9"),
                back.entries().stream().map(StartListRow::bib).toList(),
                "the wire never reorders what the import delivered");
    }

    @Test
    void emptyOptionalValuesStayEmptyStrings() throws Exception {
        StartListRow sparse = new StartListRow("12", "U16", "", "", "", "", "", "", "", "", "");

        StartListEnvelope back = ContractJson.readStartList(
                ContractJson.startList(envelope(List.of(sparse))));

        assertEquals(sparse, back.entries().getFirst());
    }

    // --- Absence -------------------------------------------------------------------------------

    @Test
    void anAbsentStartListIsGenerationZeroWithoutEntries() throws Exception {
        StartListEnvelope back = ContractJson.readStartList(
                ContractJson.startList(envelope(List.of())));

        assertEquals(0, back.generation());
        assertTrue(back.entries().isEmpty());
        assertFalse(back.present(), "this is how a bridge says it has no start list");
    }

    @Test
    void generationAndEntriesMustAgreeOnWhetherAStartListExists() {
        assertThrows(ContractViolationException.class, () -> ContractJson.startList(
                new StartListEnvelope("local", "s", 0, "IMPORT_CSV", "x.csv",
                        List.of(row("1", "U16")))),
                "entries without a generation would be a start list nobody can version");
        assertThrows(ContractViolationException.class, () -> ContractJson.startList(
                new StartListEnvelope("local", "s", 3, "IMPORT_CSV", "x.csv", List.of())),
                "an empty import does not exist; only absence has no entries");
    }

    // --- Message type --------------------------------------------------------------------------

    @Test
    void theMessageTypeIsReadableWithoutParsingTheWholeDocument() {
        assertEquals("startlist", ContractJson.typeOf(ContractJson.startList(
                envelope(List.of(row("1", "U16"))))));
        assertEquals("snapshot", ContractJson.typeOf(ContractJson.snapshot(
                new SnapshotEnvelope("local", "stream-a", 1, CanonicalState.empty(),
                        PresentationConfig.defaults()))));
        assertEquals("ack", ContractJson.typeOf(ContractJson.ack(
                new AckEnvelope("local", "stream-a", 1))));
    }

    @Test
    void theTypeIsFoundRegardlessOfItsPositionAndRejectedWhenUnusable() {
        assertEquals("startlist", ContractJson.typeOf(
                "{\"schemaVersion\":1,\"entries\":[],\"type\":\"startlist\"}"));
        assertThrows(ContractViolationException.class, () -> ContractJson.typeOf("[]"));
        assertThrows(ContractViolationException.class, () -> ContractJson.typeOf("{\"type\":7}"));
        assertThrows(ContractViolationException.class, () -> ContractJson.typeOf("{\"a\":1}"));
        assertThrows(ContractViolationException.class, () -> ContractJson.typeOf("kaputt"));
    }

    // --- Rejected payloads ---------------------------------------------------------------------

    @Test
    void aSnapshotIsNotAcceptedAsAStartListAndViceVersa() {
        String snapshot = ContractJson.snapshot(new SnapshotEnvelope("local", "stream-a", 1,
                CanonicalState.empty(), PresentationConfig.defaults()));
        String startList = ContractJson.startList(envelope(List.of(row("1", "U16"))));

        assertThrows(Exception.class, () -> ContractJson.readStartList(snapshot));
        assertThrows(Exception.class, () -> ContractJson.readSnapshot(startList));
    }

    @Test
    void anEntryWithoutBibOrClassIsRejected() {
        assertThrows(ContractViolationException.class, () -> ContractJson.startList(envelope(
                List.of(new StartListRow("", "U16", "", "", "", "", "", "", "", "", "")))));
        assertThrows(ContractViolationException.class, () -> ContractJson.startList(envelope(
                List.of(new StartListRow("12", "", "", "", "", "", "", "", "", "", "")))));
        assertThrows(ContractViolationException.class, () -> ContractJson.startList(envelope(
                List.of(new StartListRow("12", "U16", null, "", "", "", "", "", "", "", "")))));
    }

    @Test
    void theSameBibTwiceInOneClassIsRejectedButTwoClassesAreFine() {
        assertThrows(ContractViolationException.class,
                () -> ContractJson.startList(envelope(List.of(row("12", "U16"), row("12", "U16")))));

        assertNotNull(ContractJson.startList(envelope(List.of(row("12", "U16"), row("12", "U18")))));
    }

    @Test
    void envelopeMetadataIsValidated() {
        assertThrows(ContractViolationException.class, () -> ContractJson.startList(
                new StartListEnvelope("", "stream-a", 1, "IMPORT_CSV", "x", List.of(row("1", "U16")))));
        assertThrows(ContractViolationException.class, () -> ContractJson.startList(
                new StartListEnvelope("local", "", 1, "IMPORT_CSV", "x", List.of(row("1", "U16")))));
        assertThrows(ContractViolationException.class, () -> ContractJson.startList(
                new StartListEnvelope("local", "stream-a", -1, "IMPORT_CSV", "x", List.of())));
        assertThrows(ContractViolationException.class, () -> ContractJson.startList(
                new StartListEnvelope("local", "stream-a", 1, null, "x", List.of(row("1", "U16")))));
    }

    @Test
    void anOverlongValueIsRejected() {
        String tooLong = "x".repeat(ContractLimits.MAX_START_LIST_VALUE_CHARS + 1);

        assertThrows(ContractViolationException.class, () -> ContractJson.startList(envelope(
                List.of(new StartListRow("12", "U16", "", tooLong, "", "", "", "", "", "", "")))));
    }

    @Test
    void unknownFieldsAreRejectedLikeEverywhereElseInTheContract() {
        assertThrows(Exception.class, () -> ContractJson.readStartList(
                "{\"type\":\"startlist\",\"schemaVersion\":1,\"channelId\":\"local\","
                        + "\"streamId\":\"s\",\"generation\":0,\"source\":\"IMPORT_CSV\","
                        + "\"sourceLabel\":\"\",\"entries\":[],\"extra\":1}"));
    }

    // --- Realistic size ------------------------------------------------------------------------

    @Test
    void aRealisticEventSizeSurvivesTheRoundTrip() throws Exception {
        List<StartListRow> rows = realisticRows(1999, 46);

        String json = ContractJson.startList(envelope(rows));
        StartListEnvelope back = ContractJson.readStartList(json);

        assertEquals(1999, back.entries().size());
        assertEquals(rows, back.entries());
        assertEquals(46, back.entries().stream().map(StartListRow::className).distinct().count());
    }

    /**
     * A start list the bridge is allowed to import must always be publishable. Two separate
     * bounds would let an import succeed that the transport could never carry, and the operator
     * would see a successful import whose data never arrives.
     */
    @Test
    void theLargestImportableStartListStillFitsTheMessageLimit() {
        List<StartListRow> rows = realisticRows(ContractLimits.MAX_START_LIST_ENTRIES, 200);

        String json = ContractJson.startList(envelope(rows));

        assertTrue(json.length() < ContractLimits.MAX_JSON_CHARS,
                "the maximum start list encodes to " + json.length() + " characters, over the "
                        + ContractLimits.MAX_JSON_CHARS + " character message limit");
        assertTrue(json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length
                        < ContractLimits.MAX_INGEST_MESSAGE_BYTES,
                "it must also fit the ingest frame limit");
    }

    /** Field lengths in the order of a real WinLaufen export, deliberately on the long side. */
    private static List<StartListRow> realisticRows(int count, int classes) {
        List<StartListRow> rows = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            rows.add(new StartListRow(Integer.toString(index + 1),
                    "Schüler U12 männlich Gruppe " + (index % classes),
                    "10:" + String.format("%02d", index % 60) + ":15",
                    "MUSTERMANN-SCHNEIDER", "Maximilian Alexander",
                    "SK Dresden Niedersedlitz / SGO`th", "Bayerischer Skiverband", "10.5",
                    "2010", "m", "GER"));
        }
        return rows;
    }
    // --- Teams (#74) ---------------------------------------------------------------------------

    private static StartListRow team(List<StartListMember> members) {
        return new StartListRow("1", "Damen", "10:30:00", "", "", "", "SVS", "3x5", "", "", "",
                "Waldläufer I", members);
    }

    @Test
    void aTeamWithItsMembersSurvivesTheRoundTrip() throws Exception {
        StartListRow row = team(List.of(new StartListMember(1, "Anna", "MUSTER", "SV Höhenweg"),
                new StartListMember(3, "Clara", "PROBE", "")));

        StartListEnvelope back = ContractJson.readStartList(
                ContractJson.startList(envelope(List.of(row))));

        assertEquals(row, back.entries().getFirst());
    }

    @Test
    void anEntryFromAnOlderBridgeHasTheTeamFieldsUnknown() throws Exception {
        String old = """
                {"type":"startlist","schemaVersion":1,"channelId":"local","streamId":"s1",\
                "generation":2,"source":"IMPORT_CSV","sourceLabel":"Startliste.csv",\
                "entries":[{"bib":"201","className":"H30","startTime":"09:30:00",\
                "lastName":"Mustermann","firstName":"Max","club":"SV","association":"SVS",\
                "course":"10 km","birthYear":"1990","gender":"M","nation":"GER"}]}""";

        StartListRow row = ContractJson.readStartList(old).entries().getFirst();
        assertEquals(null, row.teamName());
        assertEquals(null, row.members());
    }

    @Test
    void memberPositionsAscendWithinTheBound() {
        List<List<StartListMember>> invalid = List.of(
                List.of(new StartListMember(0, "A", "", "")),
                List.of(new StartListMember(2, "A", "", ""), new StartListMember(1, "B", "", "")),
                List.of(new StartListMember(1, "A", "", ""), new StartListMember(1, "B", "", "")),
                List.of(new StartListMember(ContractLimits.MAX_TEAM_MEMBERS + 1, "A", "", "")));
        for (List<StartListMember> members : invalid) {
            assertThrows(ContractViolationException.class,
                    () -> ContractJson.startList(envelope(List.of(team(members)))), members.toString());
        }
    }

    @Test
    void aMemberValueIsBoundedAndNeverNull() {
        String tooLong = "x".repeat(ContractLimits.MAX_START_LIST_VALUE_CHARS + 1);
        assertThrows(ContractViolationException.class, () -> ContractJson.startList(
                envelope(List.of(team(List.of(new StartListMember(1, tooLong, "", "")))))));
        assertThrows(ContractViolationException.class, () -> ContractJson.startList(
                envelope(List.of(team(List.of(new StartListMember(1, null, "", "")))))));
    }

    // --- Heat start times (#189) ---------------------------------------------------------------

    private static StartListRow heats(List<String> times) {
        return new StartListRow("1", "Herren 21", "17:40:00", "MUSTER", "Max", "", "", "10.0",
                "2000", "m", "", "", List.of(), List.of("className", "heatStartTimes"), times);
    }

    @Test
    void heatStartTimesSurviveTheRoundTripWithEmptyValuesInPlace() throws Exception {
        StartListRow row = heats(List.of("17:40:00", "", "18:00:01.20", "11:30:00"));

        StartListEnvelope back = ContractJson.readStartList(
                ContractJson.startList(envelope(List.of(row))));

        assertEquals(row, back.entries().getFirst());
    }

    /** Without heats the field stays off the wire, so a live server before #189 reads the list. */
    @Test
    void aStartListWithoutHeatsHasNoHeatFieldOnTheWire() {
        assertFalse(ContractJson.startList(envelope(List.of(row("1", "U16"))))
                .contains("\"heatStartTimes\":"));
        assertFalse(ContractJson.startList(envelope(List.of(heats(List.of()))))
                .contains("\"heatStartTimes\":"));
    }

    @Test
    void heatStartTimesKeepToTheBoundAndAreNeverNull() {
        assertThrows(ContractViolationException.class, () -> ContractJson.startList(envelope(
                List.of(heats(List.of("10:00:00", "10:30:00", "11:00:00", "11:30:00", "12:00:00"))))));
        List<String> withNull = new ArrayList<>();
        withNull.add(null);
        assertThrows(ContractViolationException.class,
                () -> ContractJson.startList(envelope(List.of(heats(withNull)))));
        assertThrows(ContractViolationException.class, () -> ContractJson.startList(envelope(
                List.of(heats(List.of("x".repeat(ContractLimits.MAX_START_LIST_VALUE_CHARS + 1)))))));
    }

    /** The largest importable start list still fits when every entry has four heats. */
    @Test
    void theLargestStartListWithFourHeatsStillFitsTheMessageLimit() {
        List<StartListRow> rows = new ArrayList<>();
        for (StartListRow row : realisticRows(ContractLimits.MAX_START_LIST_ENTRIES, 200)) {
            rows.add(new StartListRow(row.bib(), row.className(), row.startTime(), row.lastName(),
                    row.firstName(), row.club(), row.association(), row.course(), row.birthYear(),
                    row.gender(), row.nation(), "", List.of(),
                    List.of("className", "startTime", "course", "heatStartTimes"),
                    List.of("10:00:15.25", "10:30:15.25", "11:00:15.25", "11:30:15.25")));
        }

        String json = ContractJson.startList(envelope(rows));

        assertTrue(json.length() < ContractLimits.MAX_JSON_CHARS, json.length() + " characters");
        assertTrue(json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length
                < ContractLimits.MAX_INGEST_MESSAGE_BYTES);
    }
}
