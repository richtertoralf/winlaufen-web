package de.winlaufen.web.bridge.source.winlaufen;

import de.winlaufen.web.bridge.state.CanonicalStateStore;
import de.winlaufen.web.contract.SourceHealth;

import java.io.BufferedInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.NoRouteToHostException;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class WinLaufenClient implements AutoCloseable {
    /** The port WinLaufen serves its Sprecher-PC interface on. Never configurable. */
    private static final int WINLAUFEN_PORT = 4444;

    /** How long a new connection may take to deliver the stream header. */
    static final int HEADER_TIMEOUT_MS = 10_000;

    private static final System.Logger LOG = System.getLogger(WinLaufenClient.class.getName());
    private final AtomicReference<ProtocolVariant> protocolVariant =
            new AtomicReference<>(ProtocolVariant.UNKNOWN);
    // Owned by the source thread, reset for every connection.
    private boolean protocolConflictReported;
    private final CanonicalStateStore store;
    // #26: records each connection's stream when switched on; null where nothing is ever recorded.
    private final StreamRecorder recorder;
    private final AtomicBoolean running = new AtomicBoolean();
    private final int port;
    private volatile String host;
    private volatile Socket socket;
    private Thread thread;
    // Local diagnosis for Bridge Control and --status (#22); never part of the published state.
    private final Clock clock = Clock.systemUTC();
    private volatile String reason;
    private volatile Instant lastDataAt;
    private final AtomicInteger connections = new AtomicInteger();
    private final Deque<Instant> rejected = new ArrayDeque<>();

    public WinLaufenClient(String host, CanonicalStateStore store) {
        this(host, WINLAUFEN_PORT, store, null);
    }

    /** @param recorder records the stream of every connection while it is switched on (#26) */
    public WinLaufenClient(String host, CanonicalStateStore store, StreamRecorder recorder) {
        this(host, WINLAUFEN_PORT, store, recorder);
    }

    /**
     * Test seam for the protocol integration tests, which need a real listening socket.
     *
     * <p>They must not claim TCP 4444: on a real Sprecher-PC that port belongs to WinLaufen, and a
     * build there would fail for a reason that has nothing to do with the code. Production always
     * uses {@link #WINLAUFEN_PORT} through the constructor above.
     */
    WinLaufenClient(String host, int port, CanonicalStateStore store) {
        this(host, port, store, null);
    }

    WinLaufenClient(String host, int port, CanonicalStateStore store, StreamRecorder recorder) {
        this.host = host;
        this.port = port;
        this.store = store;
        this.recorder = recorder;
    }

    public ProtocolVariant protocolVariant() {
        return protocolVariant.get();
    }

    public SourceDiagnostics diagnostics() {
        int rejectedNow;
        synchronized (rejected) {
            forgetOldRejections();
            rejectedNow = rejected.size();
        }
        return new SourceDiagnostics(reason, lastDataAt, Math.max(0, connections.get() - 1), rejectedNow,
                recorder == null ? null : recorder.current(), recorder == null ? null : recorder.problem(),
                recorder == null ? null : recorder.directory().toString());
    }

    private void dataArrived() {
        lastDataAt = clock.instant();
        reason = null;
    }

    private void rejectedObject() {
        synchronized (rejected) {
            rejected.addLast(clock.instant());
            forgetOldRejections();
        }
    }

    private void forgetOldRejections() {
        Instant oldest = clock.instant().minusSeconds(60);
        while (!rejected.isEmpty() && rejected.peekFirst().isBefore(oldest)) {
            rejected.removeFirst();
        }
    }

    /** The reason in the words an operator acts on; the technical detail stays in the log. */
    static String describe(Exception failure, String host) {
        if (failure instanceof UnknownHostException) {
            return "Rechner nicht gefunden: " + host;
        }
        if (failure instanceof ConnectException) {
            return "Verbindung abgelehnt – ist in WinLaufen die Sprecher-PC-Verbindung aktiviert?";
        }
        if (failure instanceof NoRouteToHostException) {
            return "Rechner nicht erreichbar: " + host;
        }
        if (failure instanceof SocketTimeoutException) {
            return "Keine Antwort von " + host + " (Zeitüberschreitung)";
        }
        if (failure instanceof EOFException) {
            return "WinLaufen hat die Verbindung beendet";
        }
        if (failure instanceof SocketException) {
            // Reset by the peer or no answer to TCP keepalive (#115).
            return "Verbindung zu " + host + " unterbrochen";
        }
        String message = failure.getMessage();
        return failure.getClass().getSimpleName() + (message == null ? "" : ": " + message);
    }

    private void recognizeProtocolVariant(ProtocolVariant detected) {
        if (detected == ProtocolVariant.UNKNOWN) return;
        protocolVariant.compareAndSet(ProtocolVariant.UNKNOWN, detected);
        ProtocolVariant previous = protocolVariant.get();
        if (previous != detected && !protocolConflictReported) {
            protocolConflictReported = true;
            LOG.log(System.Logger.Level.WARNING,
                    "Widersprüchliche WinLaufen-Protokollerkennung: {0}, danach {1}. "
                            + "Bisherige Diagnose bleibt bestehen; Datenverarbeitung läuft weiter.",
                    previous, detected);
        }
    }

    public void start() {
        if (!running.compareAndSet(false, true)) return;
        thread = Thread.ofPlatform().name("winlaufen-client").start(this::run);
    }

    public synchronized void reconnectTo(String newHost) {
        host = newHost;
        closeSocket();
        if (thread != null) thread.interrupt();
    }

    private void run() {
        int failure = 0;
        while (running.get()) {
            if (host.isEmpty()) {
                failure = 0;
                reason = null;
                protocolVariant.set(ProtocolVariant.UNKNOWN);
                store.health(SourceHealth.DISCONNECTED);
                sleep(500);
                continue;
            }
            if (!sleep(retryDelayMillis(failure))) continue;
            try {
                consumeConnection(host);
                failure = 0;
            } catch (Exception ex) {
                if (!running.get()) break;
                reason = describe(ex, host);
                boolean tcpWasConnected = socket != null && socket.isConnected();
                store.health(SourceHealth.DISCONNECTED);
                store.clockUnavailable();
                failure = tcpWasConnected ? 0 : failure + 1;
            } finally { closeSocket(); }
        }
    }

    private void consumeConnection(String targetHost) throws Exception {
        Socket connection;
        synchronized (this) {
            // A configuration change may have happened after the worker selected this host.
            // Publish the socket under the same lock as reconnectTo, so disabling the source
            // closes it even when connect has not started yet.
            if (targetHost.isEmpty() || !targetHost.equals(host)) return;
            protocolVariant.set(ProtocolVariant.UNKNOWN);
            protocolConflictReported = false;
            connection = new Socket();
            socket = connection;
        }
        connection.connect(new InetSocketAddress(targetHost, port), 5_000);
        connections.incrementAndGet();
        // Wait for the stream header in one piece: a connection given up after a short wait is
        // still a receiver for the source, and WinSpringen then skips packets of other receivers.
        connection.setSoTimeout(HEADER_TIMEOUT_MS);
        keepAlive(connection);
        InputStream received = connection.getInputStream();
        InputStream recorded = recorder == null ? received : recorder.record(received);
        // #26: the deserializer reads a few bytes at a time; behind a buffer the recording sees the
        // reads from the network, so its .times file gets one line per arrival, not per byte.
        InputStream input = recorded == received ? received : new BufferedInputStream(recorded, 8192);
        try {
            read(targetHost, connection, input);
        } finally {
            if (recorder != null) recorder.connectionEnded();
        }
    }

    private void read(String targetHost, Socket connection, InputStream input) throws Exception {
        ObjectInputStream objects = new ObjectInputStream(input);
        connection.setSoTimeout(500);
        // #115: the stream header arrived, so WinLaufen is connected, with or without a clock.
        // #249: a reason from an earlier failed attempt no longer applies.
        reason = null;
        store.health(SourceHealth.CONNECTED);
        Heartbeat heartbeat = new Heartbeat(System.nanoTime());
        WinLaufenProtocolReader reader = new WinLaufenProtocolReader(objects, value -> {
            heartbeat.accept(System.nanoTime());
            dataArrived();
            store.clock(value.wireValue());
        }, block -> {
            dataArrived();
            store.result(block);
        }, text -> {
            dataArrived();
            store.message(text);
        }, this::recognizeProtocolVariant);
        while (running.get() && targetHost.equals(host)) {
            try { reader.readNext(); }
            catch (WinLaufenProtocolReader.ProtocolException rejectedData) {
                // Unsupported application data does not invalidate Java serialization or TCP;
                // it is counted, so a disturbed source shows without changing the state.
                rejectedObject();
                // #26: with a recording running, the place in it is logged, so it can be found there.
                String position = recorder == null ? null : recorder.position();
                if (position != null) {
                    LOG.log(System.Logger.Level.WARNING, "Verworfene Anwendungsdaten (Aufzeichnung "
                            + position + "): " + rejectedData.getMessage());
                }
            }
            catch (SocketTimeoutException ignored) { }
            catch (EOFException ex) { throw ex; }
            // #115: a missing clock is no connection failure; only the competition time lapses.
            if (heartbeat.clockLapsed(System.nanoTime())) store.clockUnavailable();
        }
    }

    /**
     * #115: without clock telegrams nothing shows that WinLaufen is still there. TCP keepalive
     * notices a peer that is gone after about 15 s (5 s idle, then 3 probes 3 s apart). Where the
     * runtime cannot set these values, the operating system defaults stay.
     */
    static void keepAlive(Socket connection) {
        try {
            connection.setKeepAlive(true);
            connection.setOption(jdk.net.ExtendedSocketOptions.TCP_KEEPIDLE, 5);
            connection.setOption(jdk.net.ExtendedSocketOptions.TCP_KEEPINTERVAL, 3);
            connection.setOption(jdk.net.ExtendedSocketOptions.TCP_KEEPCOUNT, 3);
        } catch (IOException | UnsupportedOperationException | LinkageError ignored) {
            // Keepalive with the system defaults, or none; reading continues either way.
        }
    }

    /**
     * Wait before the next attempt after {@code failures} failed ones. A refused connection to
     * WinLaufen costs nothing, and an operator who just chose „Verbinden“ should not wait long, so
     * the wait stays short; an unreachable host is limited by the connect timeout anyway.
     */
    static long retryDelayMillis(int failures) {
        return switch (failures) { case 0 -> 0; case 1 -> 2_000; default -> 3_000; };
    }

    private boolean sleep(long millis) {
        try { Thread.sleep(millis); return running.get(); }
        catch (InterruptedException ignored) { return running.get(); }
    }

    private synchronized void closeSocket() {
        Socket value = socket;
        socket = null;
        if (value != null) try { value.close(); } catch (Exception ignored) { }
    }

    @Override public void close() {
        running.set(false);
        closeSocket();
        Thread value = thread;
        if (value == null) return;
        value.interrupt();
        if (value == Thread.currentThread()) return;
        try { value.join(2_000); }
        catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
    }
}
