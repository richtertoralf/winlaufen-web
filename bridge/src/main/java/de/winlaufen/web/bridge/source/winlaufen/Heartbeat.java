package de.winlaufen.web.bridge.source.winlaufen;

/**
 * Availability of the WinLaufen clock on one connection.
 *
 * <p>The clock is optional data, not the sign of a working connection (#115): WinLaufen sends it
 * only when its Abwicklung shows a time (prerequisites in WINLAUFEN_PROTOCOL.md). More than four
 * seconds without a clock telegram make the competition time unavailable; the connection stays.
 * Whether the connection works is decided by TCP alone: end of stream, an error or TCP keepalive.
 */
public final class Heartbeat {
    public static final long CLOCK_TIMEOUT_NANOS = 4_000_000_000L;
    private long lastTelegramNanos;
    private boolean clockSeen;

    public Heartbeat(long connectionStartedNanos) { lastTelegramNanos = connectionStartedNanos; }

    public void accept(long nowNanos) { lastTelegramNanos = nowNanos; clockSeen = true; }

    /** A clock was delivered on this connection and has not come for longer than the timeout. */
    public boolean clockLapsed(long nowNanos) {
        return clockSeen && nowNanos - lastTelegramNanos > CLOCK_TIMEOUT_NANOS;
    }
}
