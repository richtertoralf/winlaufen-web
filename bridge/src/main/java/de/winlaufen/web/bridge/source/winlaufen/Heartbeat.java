package de.winlaufen.web.bridge.source.winlaufen;

/**
 * Liveness of one WinLaufen connection.
 *
 * <p>While WinLaufen sends clock telegrams they are the heartbeat: more than four seconds without
 * one make the connection stale, and the client reconnects. A connection can also deliver no
 * clock at all; observed once with „Uhrzeit vom Zeitmessgerät einblenden“ and no timing device
 * (#115, prerequisites in WINLAUFEN_PROTOCOL.md). Such a connection is never reconnected for the
 * missing clock: it is stale until a result block arrives and current from then on. A peer that
 * is gone is then noticed by TCP keepalive.
 */
public final class Heartbeat {
    public static final long STALE_NANOS = 4_000_000_000L;
    private long lastTelegramNanos;
    private boolean clockSeen;
    private boolean resultSeen;

    public Heartbeat(long connectionStartedNanos) { lastTelegramNanos = connectionStartedNanos; }

    public void accept(long nowNanos) { lastTelegramNanos = nowNanos; clockSeen = true; }
    public void result() { resultSeen = true; }
    public boolean isStale(long nowNanos) { return nowNanos - lastTelegramNanos > STALE_NANOS; }

    /** Only a connection that has delivered a clock is reconnected when the clock stops. */
    public boolean reconnectsWhenStale() { return clockSeen; }

    /** A result arrived on a connection without any clock: it counts as current. */
    public boolean resultWithoutClock() { return resultSeen && !clockSeen; }
}
