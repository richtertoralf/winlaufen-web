package de.winlaufen.web.bridge.source.winlaufen;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ClockAndHeartbeatTest {
    @Test void recognizesClockTelegramWithoutInterpretingItsValue() {
        assertNull(ClockValue.parse("12:00:00"));
        assertNull(ClockValue.parse("Uhr1:00:00"));
        assertNull(ClockValue.parse("UhrAA:00:00"));
        assertNull(ClockValue.parse("Uhr01:0:00"));
        assertNull(ClockValue.parse("Uhr01:00:0"));
        assertNull(ClockValue.parse("nichtUhr01:00:00"));
        assertEquals("01:23:45", ClockValue.parse("Uhr01:23:45").wireValue());
        assertEquals("99:99:99", ClockValue.parse("Uhr99:99:99").wireValue());
    }

    @Test void everyClockTelegramKeepsTheClockAvailableRegardlessOfValue() {
        Heartbeat heartbeat = new Heartbeat(10);
        heartbeat.accept(3_000_000_010L);
        heartbeat.accept(4_000_000_010L);
        assertFalse(heartbeat.clockLapsed(8_000_000_010L));
        assertTrue(heartbeat.clockLapsed(8_000_000_011L));
    }

    /** #115: without any clock nothing lapses; a missing clock is no connection failure. */
    @Test void aConnectionWithoutAnyClockHasNothingToLapse() {
        Heartbeat heartbeat = new Heartbeat(10);
        assertFalse(heartbeat.clockLapsed(4_000_000_011L));
        assertFalse(heartbeat.clockLapsed(600_000_000_000L));
    }
}
