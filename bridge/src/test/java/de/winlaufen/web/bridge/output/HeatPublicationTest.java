package de.winlaufen.web.bridge.output;

import de.winlaufen.web.bridge.startlist.HeatRelease;
import de.winlaufen.web.bridge.startlist.StartListEntry;
import de.winlaufen.web.contract.StartListRow;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * #199: only released heats reach the live server. A heat that is not released stays in its place
 * as {@code ""}, so the index remains {@code roundOrHeat}; {@code startTime} is empty while heat 1
 * is not released. The participant is always published, and a start list without heats is not
 * affected.
 */
class HeatPublicationTest {

    private static StartListEntry entry(List<String> heats, List<String> computed) {
        return new StartListEntry("1", "Herren 21", heats.isEmpty() ? "10:00:00" : heats.getFirst(),
                "MUSTER", "Max", "SC Test", "TSV", "10.0", "2000", "m", "", "", List.of(), computed, heats);
    }

    private static final List<String> FOUR = List.of("17:40:00", "18:00:00", "11:00:00", "11:30:00");

    @Test
    void nothingReleasedPublishesTheParticipantWithoutStartTimes() {
        StartListRow row = WebSocketOutputAdapter.row(entry(FOUR,
                List.of("className", "startTime", "heatStartTimes")), HeatRelease.NONE);

        assertEquals("MUSTER", row.lastName());
        assertEquals("", row.startTime());
        assertEquals(List.of("", "", "", ""), row.heatStartTimes(), "the places stay, empty");
        assertEquals(List.of("className"), row.computed(), "nothing published is computed");
    }

    @Test
    void releasedHeatsKeepTheirPlaceAlsoWithAGap() {
        HeatRelease release = HeatRelease.NONE.withManual(Set.of(0)).withResults(Set.of(2));

        StartListRow row = WebSocketOutputAdapter.row(entry(FOUR, List.of()), release);

        assertEquals("17:40:00", row.startTime());
        assertEquals(List.of("17:40:00", "", "11:00:00", ""), row.heatStartTimes());
    }

    @Test
    void heatTwoAloneLeavesStartTimeEmpty() {
        StartListRow row = WebSocketOutputAdapter.row(entry(FOUR, List.of()),
                HeatRelease.NONE.withRecorded(Set.of(1)));

        assertEquals("", row.startTime(), "startTime is heat 1");
        assertEquals(List.of("", "18:00:00", "", ""), row.heatStartTimes());
    }

    @Test
    void aStartListWithoutHeatsIsPublishedAsBefore() {
        StartListRow row = WebSocketOutputAdapter.row(entry(List.of(), List.of()), HeatRelease.NONE);

        assertEquals("10:00:00", row.startTime());
        assertNull(row.heatStartTimes());
        assertNull(row.computed());
    }
}
