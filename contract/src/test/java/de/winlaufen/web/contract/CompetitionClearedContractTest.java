package de.winlaufen.web.contract;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #166: the operator's new competition travels as {@code competitionCleared}. */
class CompetitionClearedContractTest {

    private static String snapshot(CanonicalState state) {
        return ContractJson.snapshot(new SnapshotEnvelope("local", "stream", 1, state,
                PresentationConfig.defaults()));
    }

    /** Written only when set: until the first reset the wire format stays the one older live servers read. */
    @Test
    void theMarkerIsWrittenOnlyWhenSet() throws Exception {
        CanonicalState plain = new CanonicalState(SourceHealth.CONNECTED, "10:00:00", null, null, null,
                null, FinishHistory.empty());
        CanonicalState cleared = new CanonicalState(SourceHealth.CONNECTED, "10:00:00", null, null, null,
                null, FinishHistory.empty(), true);

        String plainJson = snapshot(plain);
        String clearedJson = snapshot(cleared);

        assertFalse(plainJson.contains("competitionCleared"), plainJson);
        assertTrue(clearedJson.contains("\"competitionCleared\":true"), clearedJson);
        assertFalse(ContractJson.readSnapshot(plainJson).state().competitionCleared());
        assertTrue(ContractJson.readSnapshot(clearedJson).state().competitionCleared());
    }

    @Test
    void theMarkerCannotAccompanyACompetition() {
        Competition competition = new Competition("Standardwettkampf", 1, 0, 0, 0, List.of());
        CanonicalState state = new CanonicalState(SourceHealth.CONNECTED, "10:00:00", competition, null,
                null, null, FinishHistory.empty(), true);

        assertThrows(ContractViolationException.class,
                () -> ContractJson.validateState(state, PresentationConfig.defaults()));
    }
}
