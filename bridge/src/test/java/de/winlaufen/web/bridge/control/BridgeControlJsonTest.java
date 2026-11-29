package de.winlaufen.web.bridge.control;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.winlaufen.web.bridge.config.BridgeConfig;
import de.winlaufen.web.bridge.config.BridgeConfigStore;
import de.winlaufen.web.bridge.config.EndpointPolicy;
import de.winlaufen.web.bridge.config.OutputTargetConfig;
import de.winlaufen.web.bridge.config.OutputTargetType;
import de.winlaufen.web.bridge.output.OutputConnectionState;
import de.winlaufen.web.bridge.output.OutputTargetRuntime;
import de.winlaufen.web.bridge.startlist.CanonicalStartList;
import de.winlaufen.web.bridge.startlist.StartListEntry;
import de.winlaufen.web.bridge.startlist.StartListSource;
import de.winlaufen.web.bridge.state.CanonicalSnapshot;
import de.winlaufen.web.contract.CanonicalState;
import de.winlaufen.web.contract.CompetitionTimeZoneSource;
import de.winlaufen.web.contract.PresentationConfig;
import de.winlaufen.web.contract.SourceHealth;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BridgeControlJsonTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void configViewIsValidJsonAndNeverContainsASecret() throws Exception {
        String json = BridgeControlJson.config(config());
        JsonNode parsed = MAPPER.readTree(json);

        assertEquals("WINLAUFEN", parsed.get("sourceType").asText());
        assertEquals("timing-pc", parsed.get("sourceHost").asText());
        assertEquals(4444, parsed.get("sourcePort").asInt());
        assertEquals(3, parsed.get("targets").size());
        assertTrue(parsed.get("targets").get(0).get("secretConfigured").asBoolean());
        assertFalse(json.contains("super-secret-value"));
        assertFalse(json.contains("another-secret-value"));
        assertFalse(json.contains(BridgeConfigStore.DEFAULT_LOCAL_SECRET));
        assertFalse(parsed.get("targets").get(0).has("secret"));
        assertTrue(parsed.get("presentation").get("showShooting").asBoolean());
        assertFalse(parsed.get("presentation").get("showNation").asBoolean());
    }

    @Test
    void aPlaintextRemoteTargetIsWarnedAboutAndEveryTargetShowsTheIdOfItsKey() throws Exception {
        JsonNode targets = MAPPER.readTree(BridgeControlJson.config(config())).get("targets");

        JsonNode local = targets.get(0);
        assertTrue(local.get("transportWarning").isNull(), "the loopback target is not warned about");
        JsonNode encrypted = targets.get(1);
        assertTrue(encrypted.get("transportWarning").isNull(), "wss needs no transport warning");
        JsonNode cloud = targets.get(2);
        assertEquals(EndpointPolicy.PLAINTEXT_WARNING, cloud.get("transportWarning").asText());

        for (JsonNode target : targets) {
            assertTrue(target.get("keyId").asText().matches("[0-9A-F]{4}-[0-9A-F]{4}"),
                    "the short id lets the operator match the waiting request at the live server");
            assertFalse(target.has("secretWarning"), "there is no known default key any more (#34)");
        }
    }

    @Test
    void statusViewStaysValidJsonForControlCharactersInAnErrorMessage() throws Exception {
        var snapshot = new CanonicalSnapshot(7,
                new CanonicalState(SourceHealth.STALE, "12:34:56", null, null, null),
                PresentationConfig.defaults());
        var runtime = new OutputTargetRuntime("local", OutputConnectionState.RETRY_WAIT, null, -1, 3,
                "Zeile1\r\n\tTab \"quote\" \\ backslash " + (char) 1 + " control");

        String json = BridgeControlJson.status(snapshot, List.of(runtime),
                CanonicalStartList.empty(), "Europe/Berlin", CompetitionTimeZoneSource.CONFIGURED, List.of());
        JsonNode parsed = MAPPER.readTree(json);

        assertEquals(7, parsed.get("sourceRevision").asLong());
        assertEquals("STALE", parsed.get("sourceHealth").asText());
        assertEquals("12:34:56", parsed.get("clock").asText());
        JsonNode output = parsed.get("outputs").get(0);
        assertEquals("RETRY_WAIT", output.get("state").asText());
        assertEquals(3, output.get("retryAttempt").asInt());
        // Round-trips unchanged, which is exactly what the hand-written escaper could not do.
        assertEquals("Zeile1\r\n\tTab \"quote\" \\ backslash " + (char) 1 + " control",
                output.get("lastError").asText());
    }

    @Test
    void nullValuesAreEncodedAsJsonNull() throws Exception {
        var snapshot = new CanonicalSnapshot(0, CanonicalState.empty(), PresentationConfig.defaults());
        var runtime = OutputTargetRuntime.initial("local", true);

        JsonNode parsed = MAPPER.readTree(BridgeControlJson.status(snapshot, List.of(runtime),
                CanonicalStartList.empty(), "Europe/Berlin", CompetitionTimeZoneSource.CONFIGURED, List.of()));
        assertTrue(parsed.get("clock").isNull());
        assertTrue(parsed.get("outputs").get(0).get("lastError").isNull());
    }

    @Test
    void statusViewReportsTheStartListWithItsDerivedClassCount() throws Exception {
        var snapshot = new CanonicalSnapshot(0, CanonicalState.empty(), PresentationConfig.defaults());
        var entries = List.of(
                entry("12", "U16"), entry("13", "U16"), entry("12", "U18"));
        var startList = new CanonicalStartList(4, StartListSource.IMPORT_XLSX, "Startliste.xlsx",
                entries);

        JsonNode parsed = MAPPER.readTree(BridgeControlJson.status(snapshot, List.of(), startList, "Europe/Berlin", CompetitionTimeZoneSource.CONFIGURED, List.of()))
                .get("startList");

        assertEquals(4, parsed.get("generation").asLong());
        assertEquals("IMPORT_XLSX", parsed.get("source").asText());
        assertEquals("Startliste.xlsx", parsed.get("sourceLabel").asText());
        assertEquals(3, parsed.get("entryCount").asInt());
        assertEquals(2, parsed.get("classCount").asInt(), "two distinct classes, not three entries");
    }

    /** #13: Bridge Control names the update and password commands of the bridge's own platform. */
    @Test
    void statusNamesThePlatformOfTheBridge() throws Exception {
        var snapshot = new CanonicalSnapshot(0, CanonicalState.empty(), PresentationConfig.defaults());
        JsonNode parsed = MAPPER.readTree(BridgeControlJson.status(snapshot, List.of(), CanonicalStartList.empty(),
                "Europe/Berlin", CompetitionTimeZoneSource.CONFIGURED, List.of()));
        assertEquals(HostPlatform.current(), parsed.get("platform").asText());
    }

    @Test
    void statusViewReportsGenerationZeroWhenNoStartListWasImported() throws Exception {
        var snapshot = new CanonicalSnapshot(0, CanonicalState.empty(), PresentationConfig.defaults());

        JsonNode parsed = MAPPER.readTree(
                        BridgeControlJson.status(snapshot, List.of(), CanonicalStartList.empty(), "Europe/Berlin", CompetitionTimeZoneSource.CONFIGURED, List.of()))
                .get("startList");

        assertEquals(0, parsed.get("generation").asLong());
        assertEquals(0, parsed.get("entryCount").asInt());
        assertEquals(0, parsed.get("classCount").asInt());
    }

    /** A start list value can contain anything the export contained; JSON must survive it. */
    @Test
    void startListValuesAreEncodedSafely() throws Exception {
        var snapshot = new CanonicalSnapshot(0, CanonicalState.empty(), PresentationConfig.defaults());
        var startList = new CanonicalStartList(1, StartListSource.IMPORT_CSV,
                "Start \"liste\"\\2026.csv", List.of(entry("12", "Schüler <U16>")));

        JsonNode parsed = MAPPER.readTree(BridgeControlJson.status(snapshot, List.of(), startList, "Europe/Berlin", CompetitionTimeZoneSource.CONFIGURED, List.of()))
                .get("startList");

        assertEquals("Start \"liste\"\\2026.csv", parsed.get("sourceLabel").asText());
        assertEquals(1, parsed.get("classCount").asInt());
    }

    private static StartListEntry entry(String bib, String className) {
        return new StartListEntry(bib, className, "", "", "", "", "", "", "", "", "");
    }

    @Test
    void errorViewIsValidJson() throws Exception {
        JsonNode parsed = MAPPER.readTree(BridgeControlJson.error("Ungültiger \"Host\"\n"));
        assertEquals("Ungültiger \"Host\"\n", parsed.get("error").asText());
        assertTrue(MAPPER.readTree(BridgeControlJson.error(null)).get("error").isTextual());
    }

    private static BridgeConfig config() {
        return new BridgeConfig("WINLAUFEN", "timing-pc", "0.0.0.0", 44442,
                List.of(
                        new OutputTargetConfig("local", OutputTargetType.LOCAL, true,
                                URI.create("ws://127.0.0.1:44441/bridge/v1/channels/local"),
                                "local", "super-secret-value"),
                        new OutputTargetConfig("club", OutputTargetType.SELFHOST, false,
                                URI.create("wss://club.example/bridge/v1/channels/race"),
                                "race", "another-secret-value"),
                        new OutputTargetConfig("selfhost-203-0-113-7-local",
                                OutputTargetType.SELFHOST, true,
                                URI.create("ws://203.0.113.7:44441/bridge/v1/channels/local"),
                                "local", BridgeConfigStore.DEFAULT_LOCAL_SECRET)),
                PresentationConfig.defaults());
    }

    /** #22: the source diagnosis and the time of the last ACK are local status, never published. */
    @Test
    void theStatusCarriesTheSourceDiagnosisAndTheTimeOfTheLastAck() throws Exception {
        var snapshot = new CanonicalSnapshot(1, new CanonicalState(SourceHealth.DISCONNECTED, null, null, null, null),
                PresentationConfig.defaults());
        var runtime = new OutputTargetRuntime("local", OutputConnectionState.CONNECTED, "s", 1, 0, null,
                java.time.Instant.parse("2026-11-29T03:00:00Z"));
        JsonNode parsed = MAPPER.readTree(BridgeControlJson.status(snapshot, List.of(runtime),
                CanonicalStartList.empty(), "Europe/Berlin", CompetitionTimeZoneSource.CONFIGURED, List.of(),
                de.winlaufen.web.bridge.source.winlaufen.ProtocolVariant.UNKNOWN,
                new de.winlaufen.web.bridge.source.winlaufen.SourceDiagnostics("Verbindung abgelehnt",
                        java.time.Instant.parse("2026-11-29T02:59:00Z"), 2, 3)));

        JsonNode source = parsed.get("sourceDiagnostics");
        assertEquals("Verbindung abgelehnt", source.get("reason").asText());
        assertEquals("2026-11-29T02:59:00Z", source.get("lastDataAt").asText());
        assertEquals(2, source.get("reconnects").asInt());
        assertEquals(3, source.get("rejectedLastMinute").asInt());
        assertEquals("2026-11-29T03:00:00Z", parsed.get("outputs").get(0).get("lastAckAt").asText());
    }

}
