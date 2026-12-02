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

    @Test void everyClockTelegramRefreshesHeartbeatRegardlessOfValue() {
        Heartbeat heartbeat = new Heartbeat(10);
        heartbeat.accept(3_000_000_010L);
        heartbeat.accept(4_000_000_010L);
        assertFalse(heartbeat.isStale(8_000_000_010L));
        assertTrue(heartbeat.isStale(8_000_000_011L));
    }

    /** #115: WinLaufen without „PC-Zeit einblenden“ sends no clock; that alone is no reason to reconnect. */
    @Test void onlyAConnectionThatDeliveredAClockIsReconnectedWhenTheClockStops() {
        Heartbeat withoutClock = new Heartbeat(10);
        assertFalse(withoutClock.reconnectsWhenStale());
        assertFalse(withoutClock.resultWithoutClock(), "no result yet: not current");
        withoutClock.result();
        assertTrue(withoutClock.resultWithoutClock(), "a result without clock counts as current");

        Heartbeat withClock = new Heartbeat(10);
        withClock.accept(20);
        withClock.result();
        assertTrue(withClock.reconnectsWhenStale());
        assertFalse(withClock.resultWithoutClock(), "with a clock the clock decides");
    }

    @Test void connectionWithoutAnyClockTelegramBecomesStale() {
        Heartbeat heartbeat = new Heartbeat(10);
        assertFalse(heartbeat.isStale(4_000_000_010L));
        assertTrue(heartbeat.isStale(4_000_000_011L));
    }
}
