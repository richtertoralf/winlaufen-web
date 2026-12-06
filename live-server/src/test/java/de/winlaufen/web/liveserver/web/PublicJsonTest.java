package de.winlaufen.web.liveserver.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.winlaufen.web.contract.CanonicalState;
import de.winlaufen.web.contract.ClassSnapshot;
import de.winlaufen.web.contract.Competition;
import de.winlaufen.web.contract.CompetitionClass;
import de.winlaufen.web.contract.CurrentFinish;
import de.winlaufen.web.contract.FinishHistory;
import de.winlaufen.web.contract.PresentationConfig;
import de.winlaufen.web.contract.SourceHealth;
import de.winlaufen.web.liveserver.state.ClockMeasurement;
import de.winlaufen.web.liveserver.state.PublishedStartList;
import de.winlaufen.web.liveserver.state.PublishedState;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PublicJsonTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void preservesWireStringsAndProducesValidJson() throws Exception {
        var table = new ClassSnapshot(7, List.of("Rang", "StNr"), List.of(List.of("01", " 7 ")));
        var competition = new Competition("Lauf", 0, 1, 0, 0,
                List.of(new CompetitionClass(0, "Klasse", 1, table)));
        var state = new CanonicalState(SourceHealth.CONNECTED, "12:34:56", competition,
                new CurrentFinish(0, 0, 7), "a\"\\\n" + (char) 1 + (char) 0x2028);

        String json = PublicJson.state(new PublishedState(3, "stream", 7, state,
                PresentationConfig.defaults(), SourceHealth.CONNECTED, true, 1_000, 1_000,
                ClockMeasurement.none()));
        JsonNode parsed = MAPPER.readTree(json);

        JsonNode snapshot = parsed.get("state").get("competition").get("classes").get(0).get("snapshot");
        assertEquals("01", snapshot.get("rows").get(0).get(0).asText());
        assertEquals(" 7 ", snapshot.get("rows").get(0).get(1).asText(), "wire padding is preserved");
        assertEquals("a\"\\\n" + (char) 1 + (char) 0x2028, parsed.get("state").get("message").asText());
        assertTrue(json.contains("\\u0001"));
        assertTrue(json.contains("\\u2028"));
        assertEquals(3, parsed.get("publicationRevision").asLong());
        assertEquals(7, snapshot.get("revision").asLong());
        assertEquals(0, parsed.get("state").get("currentFinish").get("classIndex").asInt());
        assertEquals(7, parsed.get("state").get("currentFinish").get("snapshotRevision").asLong());
    }

    @Test
    void emptyStateIsValidJsonWithExplicitNulls() throws Exception {
        JsonNode parsed = MAPPER.readTree(PublicJson.state(PublishedState.empty()));

        assertEquals("DISCONNECTED", parsed.get("state").get("health").asText());
        assertTrue(parsed.get("state").get("clock").isNull());
        assertTrue(parsed.get("state").get("competition").isNull());
        assertTrue(parsed.get("state").get("currentFinish").isNull());
        assertTrue(parsed.get("state").get("message").isNull());
        assertEquals(0, parsed.get("publicationRevision").asLong());
    }

    @Test
    void classWithoutSnapshotIsValidJson() throws Exception {
        var competition = new Competition("Lauf", 0, 2, 0, 3,
                List.of(new CompetitionClass(0, "A", 1, null),
                        new CompetitionClass(1, "B", 1,
                                new ClassSnapshot(2, List.of("Rang"), List.of(List.of("1"))))));
        var state = new CanonicalState(SourceHealth.STALE, "00:00:00", competition, null, null);

        JsonNode parsed = MAPPER.readTree(PublicJson.state(
                new PublishedState(1, "s", 2, state, PresentationConfig.defaults(),
                        SourceHealth.CONNECTED, true, 1_000, 1_000,
                ClockMeasurement.none())));

        assertTrue(parsed.get("state").get("competition").get("classes").get(0).get("snapshot").isNull());
        assertEquals(3, parsed.get("state").get("competition").get("roundOrHeat").asInt());
        assertTrue(parsed.get("state").get("competition").get("classes").get(1).get("snapshot")
                .get("roundOrHeat").isNull(), "an older bridge supplied no round");
        assertTrue(parsed.get("state").get("competition").get("classes").get(1).get("rounds").isNull(),
                "an older bridge supplied no round tables");
    }

    @Test
    void everyClassCarriesTheTableOfEveryDeliveredRound() throws Exception {
        var round0 = new ClassSnapshot(1, List.of("Rang"), List.of(List.of("1"), List.of("2")), 0);
        var round2 = new ClassSnapshot(2, List.of("Rang"), List.of(List.of("1")), 2);
        var competition = new Competition("Standardwettkampf", 1, 2, 0, 0,
                List.of(new CompetitionClass(0, "A", 2, round0, List.of(round0, round2)),
                        new CompetitionClass(1, "B", 2, null, List.of())));
        var state = new CanonicalState(SourceHealth.CONNECTED, null, competition, null, null);

        JsonNode classes = MAPPER.readTree(PublicJson.state(
                new PublishedState(1, "s", 2, state, PresentationConfig.defaults(),
                        SourceHealth.CONNECTED, true, 1_000, 1_000, ClockMeasurement.none())))
                .get("state").get("competition").get("classes");

        JsonNode rounds = classes.get(0).get("rounds");
        assertEquals(2, rounds.size());
        assertEquals(0, rounds.get(0).get("roundOrHeat").asInt());
        assertEquals(2, rounds.get(0).get("rows").size());
        assertEquals(2, rounds.get(1).get("roundOrHeat").asInt());
        assertEquals(2, rounds.get(1).get("revision").asLong());
        assertEquals(classes.get(0).get("snapshot"), rounds.get(0), "same form as snapshot");
        assertTrue(classes.get(1).get("rounds").isArray());
        assertEquals(0, classes.get(1).get("rounds").size());
    }

    @Test
    void eachTableAndHintNamesTheRoundOfItsOwnBlock() throws Exception {
        var competition = new Competition("Lauf", 0, 2, 0, 0,
                List.of(new CompetitionClass(0, "A", 0,
                                new ClassSnapshot(1, List.of("Rang"), List.of(List.of("1")), 2)),
                        new CompetitionClass(1, "B", 0,
                                new ClassSnapshot(2, List.of("Rang"), List.of(List.of("1")), 0))));
        var history = FinishHistory.empty()
                .append(1, 0, "A", 0, List.of("Rang"), List.of("1"), 2)
                .append(2, 1, "B", 0, List.of("Rang"), List.of("1"), 0);
        var state = new CanonicalState(SourceHealth.CONNECTED, null, competition,
                new CurrentFinish(1, 0, 2), null, null, history);

        JsonNode parsed = MAPPER.readTree(PublicJson.state(
                new PublishedState(1, "s", 2, state, PresentationConfig.defaults(),
                        SourceHealth.CONNECTED, true, 1_000, 1_000, ClockMeasurement.none())));

        JsonNode classes = parsed.get("state").get("competition").get("classes");
        assertEquals(2, classes.get(0).get("snapshot").get("roundOrHeat").asInt());
        assertEquals(0, classes.get(1).get("snapshot").get("roundOrHeat").asInt());
        assertEquals(0, parsed.get("state").get("competition").get("roundOrHeat").asInt());
        JsonNode hints = parsed.get("state").get("finishHistory").get("hints");
        assertEquals(2, hints.get(0).get("roundOrHeat").asInt());
        assertEquals(0, hints.get(1).get("roundOrHeat").asInt());
    }

    @Test
    void browserSnapshotCarriesTheSameStateAsTheReadApi() throws Exception {
        var competition = new Competition("Standardwettkampf", 1, 1, 0, 11,
                List.of(new CompetitionClass(0, "Männer", 11,
                        new ClassSnapshot(4, List.of("Rang", "StNr"), List.of(List.of("1", "1")), 11))));
        var history = FinishHistory.empty().append(4, 0, "Männer", 0, List.of("Rang", "StNr"),
                List.of("1", "1"), 11);
        var state = new CanonicalState(SourceHealth.CONNECTED, "21:07:19", competition,
                new CurrentFinish(0, 0, 4), "Hallo", null, history);
        var published = new PublishedState(5, "stream", 4, state, PresentationConfig.defaults(),
                SourceHealth.CONNECTED, true, 1_000, 1_000, ClockMeasurement.none());

        JsonNode browser = MAPPER.readTree(PublicJson.state(published));
        JsonNode api = MAPPER.readTree(PublicJson.apiState("local", published,
                PublishedStartList.empty(), Instant.ofEpochMilli(2_000)));

        assertEquals(api.get("state"), browser.get("state"));
        assertEquals(api.get("presentation"), browser.get("presentation"));
        assertEquals(api.get("publicationRevision"), browser.get("publicationRevision"));
    }

    /** #193: the browser and the read API publish the event exactly as the bridge resolved it. */
    @Test
    void thePresentationCarriesTheResolvedEventOrNull() throws Exception {
        var event = new de.winlaufen.web.contract.EventInfo("Beispiellauf", "Musterberg", "21.11.2031",
                new de.winlaufen.web.contract.EventInfo.Origins("OPERATOR", "IMPORT_WTK", "IMPORT_WTK"));
        var withEvent = new PublishedState(5, "stream", 4, CanonicalState.empty(),
                PresentationConfig.defaults().withEvent(event), SourceHealth.CONNECTED, true, 1_000, 1_000,
                ClockMeasurement.none());
        JsonNode browser = MAPPER.readTree(PublicJson.state(withEvent)).get("presentation").get("event");
        JsonNode api = MAPPER.readTree(PublicJson.apiState("local", withEvent, PublishedStartList.empty(),
                Instant.ofEpochMilli(2_000))).get("presentation").get("event");
        assertEquals("Beispiellauf", browser.get("title").asText());
        assertEquals("OPERATOR", browser.get("origins").get("title").asText());
        assertEquals("IMPORT_WTK", browser.get("origins").get("date").asText());
        assertEquals(browser, api);

        var without = new PublishedState(5, "stream", 4, CanonicalState.empty(),
                PresentationConfig.defaults(), SourceHealth.CONNECTED, true, 1_000, 1_000,
                ClockMeasurement.none());
        assertTrue(MAPPER.readTree(PublicJson.state(without)).get("presentation").get("event").isNull(),
                "nothing set is null, not a missing key");
    }

    @Test
    void publicPayloadNeverCarriesBridgeConfiguration() throws Exception {
        String json = PublicJson.state(PublishedState.empty());
        assertFalse(json.contains("secret"));
        assertFalse(json.contains("endpoint"));
        assertFalse(json.contains("sourceHost"));
        assertFalse(json.contains("targets"));
        assertFalse(json.contains("streamId"));
        MAPPER.readTree(json);
    }

    @Test
    void runtimeHintIsValidJsonAndExposesOnlyTheBrowserEndpoint() throws Exception {
        JsonNode parsed = MAPPER.readTree(PublicJson.runtime(44441));
        assertEquals(44441, parsed.get("webSocketPort").asInt());
        assertEquals("/live/v1", parsed.get("webSocketPath").asText());
        assertEquals(2, parsed.size());
    }
}
