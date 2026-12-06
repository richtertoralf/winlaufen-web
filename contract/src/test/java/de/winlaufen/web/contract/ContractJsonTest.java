package de.winlaufen.web.contract;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContractJsonTest {

    @Test
    void roundTripsAuthoritativeSnapshotAndAck() throws Exception {
        var table = new ClassSnapshot(4, List.of("Rang", "Schießen"), List.of(List.of("01", "1 0 2 0 ")));
        var competition = new Competition("Standardwettkampf", 1, 1, 0, 0,
                List.of(new CompetitionClass(0, "U15", 0, table)));
        var envelope = new SnapshotEnvelope("local", "stream", 5,
                new CanonicalState(SourceHealth.CONNECTED, "99:99:99", competition,
                        new CurrentFinish(0, 0, 4), "Hallo"),
                PresentationConfig.defaults());

        assertEquals(envelope, ContractJson.readSnapshot(ContractJson.snapshot(envelope)));

        var ack = new AckEnvelope("local", "stream", 5);
        assertEquals(ack, ContractJson.readAck(ContractJson.ack(ack)));
    }

    /** The round of a table and of a hint travels unchanged; an absent one stays absent. */
    @Test
    void roundTripsTheDeliveredRoundOfTablesAndHints() throws Exception {
        var withRound = new ClassSnapshot(4, List.of("Rang"), List.of(List.of("1")), 7);
        var withoutRound = new ClassSnapshot(3, List.of("Rang"), List.of(List.of("1")));
        var competition = new Competition("Standardwettkampf", 1, 2, 0, 7,
                List.of(new CompetitionClass(0, "A", 0, withoutRound),
                        new CompetitionClass(1, "B", 0, withRound)));
        var history = FinishHistory.empty()
                .append(3, 0, "A", 0, List.of("Rang"), List.of("1"), null)
                .append(4, 1, "B", 0, List.of("Rang"), List.of("1"), 7);
        var envelope = new SnapshotEnvelope("local", "stream", 4,
                new CanonicalState(SourceHealth.CONNECTED, null, competition,
                        new CurrentFinish(1, 0, 4), null, null, history),
                PresentationConfig.defaults());

        var read = ContractJson.readSnapshot(ContractJson.snapshot(envelope));

        assertEquals(envelope, read);
        assertEquals(7, read.state().competition().classes().get(1).snapshot().roundOrHeat());
        assertNull(read.state().competition().classes().get(0).snapshot().roundOrHeat());
        assertNull(read.state().finishHistory().hints().get(0).roundOrHeat());
        assertEquals(7, read.state().finishHistory().hints().get(1).roundOrHeat());
    }

    /**
     * #104: the hints of one block share its revision and carry their origin; an absent origin
     * (a bridge before 0.5.1) stays absent, and an unknown one is refused.
     */
    @Test
    void hintsOfOneBlockShareTheRevisionAndCarryTheirOrigin() throws Exception {
        var table = new ClassSnapshot(4, List.of("Rang", "StNr"), List.of(List.of("1", "9"), List.of("2", "6")), 0);
        var competition = new Competition("Standardwettkampf", 1, 1, 0, 0,
                List.of(new CompetitionClass(0, "A", 0, table)));
        var history = FinishHistory.empty()
                .append(3, 0, "A", 0, List.of("Rang", "StNr"), List.of("1", "4"), 0)
                .append(4, 0, "A", 0, List.of("Rang", "StNr"), List.of("1", "9"), 0, FinishHint.TABLE_NEW)
                .append(4, 0, "A", 1, List.of("Rang", "StNr"), List.of("2", "6"), 0, FinishHint.POINTER);
        var envelope = new SnapshotEnvelope("local", "stream", 4,
                new CanonicalState(SourceHealth.CONNECTED, null, competition,
                        new CurrentFinish(0, 1, 4), null, null, history),
                PresentationConfig.defaults());

        String json = ContractJson.snapshot(envelope);
        var read = ContractJson.readSnapshot(json);

        assertEquals(envelope, read);
        assertNull(read.state().finishHistory().hints().get(0).origin());
        assertEquals(FinishHint.TABLE_NEW, read.state().finishHistory().hints().get(1).origin());
        assertThrows(ContractViolationException.class,
                () -> ContractJson.readSnapshot(json.replace("\"table_new\"", "\"guessed\"")));
    }

    @Test
    void roundTripsTheTableOfEveryRound() throws Exception {
        var round0 = new ClassSnapshot(3, List.of("Rang"), List.of(List.of("1"), List.of("2")), 0);
        var round1 = new ClassSnapshot(4, List.of("Rang"), List.of(List.of("1")), 1);
        var competition = new Competition("Standardwettkampf", 1, 2, 0, 0,
                List.of(new CompetitionClass(0, "A", 1, round0, List.of(round0, round1)),
                        new CompetitionClass(1, "B", 1, null, List.of())));
        var envelope = new SnapshotEnvelope("local", "stream", 4,
                new CanonicalState(SourceHealth.CONNECTED, null, competition, null, null),
                PresentationConfig.defaults());

        var read = ContractJson.readSnapshot(ContractJson.snapshot(envelope));

        assertEquals(envelope, read);
        assertEquals(List.of(round0, round1), read.state().competition().classes().get(0).rounds());
        assertTrue(read.state().competition().classes().get(1).rounds().isEmpty());
    }

    @Test
    void rejectsRoundTablesThatCannotBeLookedUpByTheirRound() {
        var round0 = new ClassSnapshot(3, List.of("Rang"), List.of(List.of("1")), 0);
        var again0 = new ClassSnapshot(4, List.of("Rang"), List.of(List.of("1")), 0);
        var noRound = new ClassSnapshot(5, List.of("Rang"), List.of(List.of("1")));
        for (List<ClassSnapshot> rounds : List.of(List.of(round0, again0), List.of(noRound))) {
            var competition = new Competition("Standardwettkampf", 1, 1, 0, 0,
                    List.of(new CompetitionClass(0, "A", 1, round0, rounds)));
            var state = new CanonicalState(SourceHealth.CONNECTED, null, competition, null, null);
            assertThrows(ContractViolationException.class,
                    () -> ContractJson.validateState(state, PresentationConfig.defaults()));
        }
    }

    @Test
    void supportsEmptyOptionalState() throws Exception {
        var value = new SnapshotEnvelope("local", "stream", 0, CanonicalState.empty(),
                PresentationConfig.defaults());
        assertEquals(value, ContractJson.readSnapshot(ContractJson.snapshot(value)));
    }

    /** #193: the resolved event travels with the presentation; without one the wire format is unchanged. */
    @Test
    void roundTripsThePresentationEventAndOmitsAnEmptyOne() throws Exception {
        var event = new EventInfo("Beispiellauf", "Musterberg", "",
                new EventInfo.Origins(EventInfo.OPERATOR, EventInfo.IMPORT_WTK, null));
        var value = new SnapshotEnvelope("local", "stream", 1, CanonicalState.empty(),
                PresentationConfig.defaults().withEvent(event));
        String json = ContractJson.snapshot(value);
        assertTrue(json.contains("\"event\":{\"title\":\"Beispiellauf\",\"place\":\"Musterberg\",\"date\":\"\","
                + "\"origins\":{\"title\":\"OPERATOR\",\"place\":\"IMPORT_WTK\",\"date\":null}}"), json);
        assertEquals(value, ContractJson.readSnapshot(json));

        String without = ContractJson.snapshot(new SnapshotEnvelope("local", "stream", 1,
                CanonicalState.empty(), PresentationConfig.defaults().withEvent(new EventInfo("", "", "", null))));
        assertFalse(without.contains("\"event\""), "an empty event is not published at all");
    }

    @Test
    void rejectsAnEventValueWithoutOriginOrWithAnUnknownOne() {
        for (var origins : List.of(new EventInfo.Origins(null, null, null),
                new EventInfo.Origins("MANUAL", null, null))) {
            var presentation = PresentationConfig.defaults()
                    .withEvent(new EventInfo("Beispiellauf", "", "", origins));
            assertThrows(ContractViolationException.class,
                    () -> ContractJson.validateState(CanonicalState.empty(), presentation));
        }
        var orphan = PresentationConfig.defaults().withEvent(new EventInfo("Beispiellauf", "", "",
                new EventInfo.Origins(EventInfo.OPERATOR, EventInfo.OPERATOR, null)));
        assertThrows(ContractViolationException.class,
                () -> ContractJson.validateState(CanonicalState.empty(), orphan),
                "an empty value has no origin");
        var tooLong = PresentationConfig.defaults().withEvent(new EventInfo(
                "x".repeat(ContractLimits.MAX_START_LIST_VALUE_CHARS + 1), "", "",
                new EventInfo.Origins(EventInfo.OPERATOR, null, null)));
        assertThrows(ContractViolationException.class,
                () -> ContractJson.validateState(CanonicalState.empty(), tooLong));
    }

    @Test
    void rejectsUnknownFieldOnAnOtherwiseValidSnapshot() {
        String valid = ContractJson.snapshot(new SnapshotEnvelope("local", "stream", 1,
                CanonicalState.empty(), PresentationConfig.defaults()));
        String withExtraField = valid.replaceFirst("\\{", "{\"unknown\":1,");
        assertThrows(Exception.class, () -> ContractJson.readSnapshot(withExtraField));
    }

    @Test
    void rejectsForeignSchemaVersionWithoutPartialInterpretation() {
        String valid = ContractJson.snapshot(new SnapshotEnvelope("local", "stream", 1,
                CanonicalState.empty(), PresentationConfig.defaults()));
        String otherMajor = valid.replace("\"schemaVersion\":1", "\"schemaVersion\":2");
        assertThrows(ContractViolationException.class, () -> ContractJson.readSnapshot(otherMajor));

        String wrongType = valid.replace("\"type\":\"snapshot\"", "\"type\":\"delta\"");
        assertThrows(ContractViolationException.class, () -> ContractJson.readSnapshot(wrongType));
    }

    @Test
    void rejectsWrongAckVersionAndOversizedPayload() {
        assertThrows(Exception.class, () -> ContractJson.readAck(
                "{\"type\":\"ack\",\"schemaVersion\":2,\"channelId\":\"local\","
                        + "\"streamId\":\"s\",\"sourceRevision\":0}"));
        assertThrows(ContractViolationException.class,
                () -> ContractJson.readSnapshot("x".repeat(ContractLimits.MAX_JSON_CHARS + 1)));
        assertThrows(ContractViolationException.class,
                () -> ContractJson.readAck("x".repeat(ContractLimits.MAX_ACK_CHARS + 1)));
    }

    @Test
    void rejectsForgedAckIdentifiers() {
        assertThrows(ContractViolationException.class,
                () -> ContractJson.ack(new AckEnvelope("", "stream", 1)));
        assertThrows(ContractViolationException.class,
                () -> ContractJson.ack(new AckEnvelope("local", " ", 1)));
        assertThrows(ContractViolationException.class,
                () -> ContractJson.ack(new AckEnvelope("local", "stream", -1)));
        assertThrows(ContractViolationException.class, () -> ContractJson.ack(new AckEnvelope(
                "x".repeat(ContractLimits.MAX_IDENTIFIER_CHARS + 1), "stream", 1)));
    }

    @Test
    void enforcesStructuralTableLimits() {
        assertThrows(ContractViolationException.class,
                () -> validate(table(ContractLimits.MAX_HEADERS + 1, 1)));
        assertThrows(ContractViolationException.class,
                () -> validate(table(2, ContractLimits.MAX_ROWS + 1)));
        assertThrows(ContractViolationException.class, () -> validate(new ClassSnapshot(1,
                List.of("Rang"), List.of(List.of("x".repeat(ContractLimits.MAX_CELL_CHARS + 1))))));
        assertThrows(ContractViolationException.class, () -> validate(new ClassSnapshot(1,
                List.of("Rang", "StNr"), List.of(List.of("1")))));
        assertThrows(ContractViolationException.class,
                () -> validate(new ClassSnapshot(1, List.of(), List.of())));
    }

    @Test
    void acceptsTablesExactlyOnTheLimit() {
        validate(table(ContractLimits.MAX_HEADERS, 1));
        validate(new ClassSnapshot(1, List.of("Rang"),
                List.of(List.of("x".repeat(ContractLimits.MAX_CELL_CHARS)))));
    }

    @Test
    void rejectsInconsistentIndicesAndOversizedMessage() {
        var competition = new Competition("Lauf", 1, 1, 0, 0,
                List.of(new CompetitionClass(0, "U15", 0, null)));
        assertThrows(ContractViolationException.class, () -> ContractJson.validateState(
                new CanonicalState(SourceHealth.CONNECTED, null, competition,
                        new CurrentFinish(1, 0, 1), null), PresentationConfig.defaults()));
        assertThrows(ContractViolationException.class, () -> ContractJson.validateState(
                new CanonicalState(SourceHealth.CONNECTED, null, competition,
                        new CurrentFinish(0, -1, 1), null), PresentationConfig.defaults()));
        assertThrows(ContractViolationException.class, () -> ContractJson.validateState(
                new CanonicalState(SourceHealth.CONNECTED, null, null, null,
                        "x".repeat(ContractLimits.MAX_MESSAGE_CHARS + 1)),
                PresentationConfig.defaults()));
        assertThrows(ContractViolationException.class, () -> ContractJson.validateState(
                new CanonicalState(SourceHealth.CONNECTED, null,
                        new Competition("Lauf", 1, 2, 0, 0,
                                List.of(new CompetitionClass(0, "U15", 0, null))),
                        null, null),
                PresentationConfig.defaults()));
    }

    @Test
    void contractViolationsAreDistinguishableFromTransportProblems() {
        var thrown = assertThrows(ContractViolationException.class,
                () -> ContractJson.readSnapshot("x".repeat(ContractLimits.MAX_JSON_CHARS + 1)));
        assertTrue(thrown instanceof IllegalArgumentException);
    }

    private static void validate(ClassSnapshot snapshot) {
        var competition = new Competition("Lauf", 1, 1, 0, 0,
                List.of(new CompetitionClass(0, "U15", 0, snapshot)));
        ContractJson.validateState(
                new CanonicalState(SourceHealth.CONNECTED, null, competition, null, null),
                PresentationConfig.defaults());
    }

    private static ClassSnapshot table(int columns, int rowCount) {
        List<String> headers = new ArrayList<>(columns);
        for (int index = 0; index < columns; index++) {
            headers.add("H" + index);
        }
        List<List<String>> rows = new ArrayList<>(rowCount);
        for (int index = 0; index < rowCount; index++) {
            rows.add(headers.stream().map(header -> "v").toList());
        }
        return new ClassSnapshot(1, headers, rows);
    }
}
