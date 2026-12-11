package de.winlaufen.web.bridge.startlist;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StartListChangesTest {

    @Test
    void aStartTimeWithoutLeadingZeroIsTheSameTime() {
        // The export writes 9:00:30, the competition file gives 09:00:30 (#204, DSV sprint at 9:00).
        StartListChanges.Result result = StartListChanges.between(
                List.of(entry("09:00:30")), List.of(entry("9:00:30")));

        assertEquals(0, result.count());
    }

    @Test
    void anotherStartTimeIsStillAChange() {
        StartListChanges.Result result = StartListChanges.between(
                List.of(entry("09:00:30")), List.of(entry("9:01:00")));

        assertEquals(List.of(new StartListChange("2", "Herren 21", "startTime", "09:00:30", "9:01:00")),
                result.changes());
    }

    private static StartListEntry entry(String startTime) {
        return new StartListEntry("2", "Herren 21", startTime, "MUSTER", "Max", "SV Testdorf", "TSV",
                "10.0", "2000", "m", "");
    }
}
