package de.winlaufen.web.bridge.output;

import de.winlaufen.web.contract.BridgeKey;

import de.winlaufen.web.bridge.config.OutputTargetConfig;
import de.winlaufen.web.bridge.startlist.CanonicalStartList;
import de.winlaufen.web.bridge.startlist.HeatRelease;
import de.winlaufen.web.bridge.startlist.StartListEntry;
import de.winlaufen.web.bridge.state.CanonicalSnapshot;
import de.winlaufen.web.contract.AckEnvelope;
import de.winlaufen.web.contract.ContractJson;
import de.winlaufen.web.contract.ContractViolationException;
import de.winlaufen.web.contract.SnapshotEnvelope;
import de.winlaufen.web.contract.StartListEnvelope;
import de.winlaufen.web.contract.StartListRow;
import de.winlaufen.web.contract.StartListSourceInfo;
import de.winlaufen.web.bridge.startlist.StartListOrigin;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.framing.CloseFrame;
import org.java_websocket.handshake.ServerHandshake;

import java.net.InetAddress;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Outgoing WebSocket connection for one output target.
 *
 * <p>Owns its own worker thread, socket, retry counter and ACK state. It holds at most the newest
 * canonical snapshot; older unsent snapshots are replaced because every snapshot is complete and
 * authoritative, including its bounded original finish-hint history. Coalescing does not discard
 * hints still inside that retention window. A failure here never reaches the source or another target.
 */
public final class WebSocketOutputAdapter implements LiveOutputAdapter {

    /** Retry curve: immediately, then 2 s, then 5 s, then every 10 s. */
    static final long[] RETRY_DELAYS_MILLIS = {0L, 2_000L, 5_000L, 10_000L};

    /** Close codes and name header of the live server's approval (#14); see LiveWebSocketServer. */
    static final int CLOSE_APPROVAL_PENDING = 4001;
    static final int CLOSE_APPROVAL_REVOKED = 4003;
    /** The live server already has another writing bridge (#15); see LiveWebSocketServer. */
    static final int CLOSE_WRITER_ACTIVE = 4009;
    static final String BRIDGE_NAME_HEADER = "X-Bridge-Name";
    /** Shown to the operator next to the short id of a waiting bridge. */
    private static final String BRIDGE_NAME = hostName();

    /** Grace period before an open but silent target stops being reported as healthy. */
    static final long ACK_STALE_NANOS = 15_000_000_000L;

    private static final long CONNECT_TIMEOUT_SECONDS = 5L;
    private static final long SEND_POLL_MILLIS = 1_000L;
    private static final long STABLE_CONNECTION_NANOS = 2_000_000_000L;
    private static final int MAX_ERROR_CHARS = 200;
    /** No real generation, so the first delivery on a connection always happens. */
    private static final long UNSENT_GENERATION = -1;

    private final OutputTargetConfig config;
    private final String streamId;
    private final long ackStaleNanos;
    private final AtomicReference<CanonicalSnapshot> latest;
    private final AtomicReference<CanonicalStartList> latestStartList =
            new AtomicReference<>(CanonicalStartList.empty());
    private final AtomicReference<OutputTargetRuntime> runtime;
    private final AtomicBoolean running = new AtomicBoolean();

    /** Notified when a new snapshot or an ACK arrives. Never shortens the retry backoff. */
    private final Object dataSignal = new Object();
    /** Notified only by {@link #close()}, so shutdown interrupts a pending retry wait. */
    private final Object lifecycleSignal = new Object();

    private volatile WebSocketClient client;
    private volatile Thread worker;
    private volatile long lastAckProgressNanos;
    private volatile long lastSentRevision = -1;
    /** Forces a full snapshot after every handshake, even when nothing changed meanwhile. */
    private volatile boolean resyncPending;
    /**
     * Generation of the start list this connection has already carried. Reset per connection, so
     * every fresh connection receives the current start list again — including the absent one.
     */
    private volatile long sentStartListGeneration = UNSENT_GENERATION;

    public WebSocketOutputAdapter(OutputTargetConfig config, String streamId,
                                  CanonicalSnapshot initial) {
        this(config, streamId, initial, ACK_STALE_NANOS);
    }

    /** Test seam: allows shortening the ACK grace period without slowing the suite down. */
    WebSocketOutputAdapter(OutputTargetConfig config, String streamId, CanonicalSnapshot initial,
                           long ackStaleNanos) {
        this.config = config;
        this.streamId = streamId;
        this.ackStaleNanos = ackStaleNanos;
        this.latest = new AtomicReference<>(initial);
        this.runtime = new AtomicReference<>(OutputTargetRuntime.initial(config.id(), config.enabled()));
    }

    @Override
    public void start() {
        if (!config.enabled() || !running.compareAndSet(false, true)) {
            return;
        }
        worker = Thread.ofPlatform().name("output-" + config.id()).start(this::run);
    }

    @Override
    public void publish(CanonicalSnapshot value) {
        latest.set(value);
        wakeData();
    }

    @Override
    public void publishStartList(CanonicalStartList value) {
        latestStartList.set(value);
        wakeData();
    }

    @Override
    public OutputTargetRuntime runtime() {
        return runtime.get();
    }

    @Override
    public void close() {
        running.set(false);
        WebSocketClient current = client;
        if (current != null) {
            current.close();
        }
        wakeData();
        synchronized (lifecycleSignal) {
            lifecycleSignal.notifyAll();
        }
        Thread thread = worker;
        if (thread != null && thread != Thread.currentThread()) {
            try {
                thread.join(2_000);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void run() {
        int failures = 0;
        while (running.get()) {
            long delay = retryDelayMillis(failures);
            // While the live server waits for the operator's approval the target keeps saying so,
            // also between the attempts, instead of flickering through "unreachable".
            boolean awaiting = runtime.get().state() == OutputConnectionState.AWAITING_APPROVAL;
            if (delay > 0) {
                if (!awaiting) {
                    setState(OutputConnectionState.RETRY_WAIT, failures, runtime.get().lastError());
                }
                awaitRetryDelay(delay);
                if (!running.get()) {
                    break;
                }
            }
            if (!awaiting) {
                setState(OutputConnectionState.CONNECTING, failures, null);
            }
            try {
                failures = consumeConnection() ? 0 : failures + 1;
            } catch (Exception ex) {
                if (!running.get()) {
                    break;
                }
                failures++;
                setState(OutputConnectionState.RETRY_WAIT, failures, safe(ex));
            }
        }
    }

    static long retryDelayMillis(int failures) {
        return RETRY_DELAYS_MILLIS[Math.min(failures, RETRY_DELAYS_MILLIS.length - 1)];
    }

    /**
     * @return {@code true} when the connection was established and stayed usable long enough to
     *         reset the retry counter. A target that accepts and immediately drops keeps backing off.
     */
    private boolean consumeConnection() throws Exception {
        Client connection = new Client(config.endpoint(), Map.of(
                "Authorization", "Bearer " + config.secret(),
                BRIDGE_NAME_HEADER, BRIDGE_NAME));
        client = connection;
        try {
            if (!connection.connectBlocking(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                // A live server waiting for approval may close before connectBlocking reports.
                if (refusedByLiveServer(connection)) {
                    return false;
                }
                // The cause, for example an untrusted certificate or a host name that does not
                // match it with wss, is what the operator needs to see.
                String cause = connection.failure;
                throw new IllegalStateException(cause == null ? "Verbindungsaufbau fehlgeschlagen"
                        : "Verbindungsaufbau fehlgeschlagen: " + cause);
            }
            long openedNanos = System.nanoTime();
            lastSentRevision = -1;
            lastAckProgressNanos = openedNanos;
            resyncPending = true;
            sentStartListGeneration = UNSENT_GENERATION;
            try {
                while (running.get() && connection.isOpen()) {
                    deliver(connection);
                    awaitData();
                }
            } catch (RuntimeException sendOnClosedConnection) {
                if (!refusedByLiveServer(connection)) {
                    throw sendOnClosedConnection;
                }
                return false;
            }
            if (refusedByLiveServer(connection)) {
                return false;
            }
            boolean stable = System.nanoTime() - openedNanos >= STABLE_CONNECTION_NANOS;
            if (running.get() && !stable) {
                setState(OutputConnectionState.RETRY_WAIT, 0, "Verbindung sofort wieder geschlossen");
            }
            return stable;
        } finally {
            connection.close();
            client = null;
        }
    }

    /**
     * Whether the live server closed this connection on purpose: it waits for the operator's
     * approval (#14), or another bridge already writes into this instance (#15). The reason
     * arrives in onClose, possibly just after the connection stopped being open. A refused
     * second writer keeps retrying with the usual back-off, so it takes over once the first ends.
     */
    private boolean refusedByLiveServer(Client connection) throws InterruptedException {
        if (!running.get() || !connection.closed.await(1, TimeUnit.SECONDS)) {
            return false;
        }
        if (connection.writerActive) {
            setState(OutputConnectionState.RETRY_WAIT, runtime.get().retryAttempt(),
                    "Am Live Server schreibt bereits eine andere Bridge in diesen Kanal");
            return true;
        }
        if (connection.approvalRefusal == null) {
            return false;
        }
        setState(OutputConnectionState.AWAITING_APPROVAL, 0, connection.approvalRefusal);
        return true;
    }

    private void deliver(Client connection) {
        deliverStartList(connection);
        CanonicalSnapshot value = latest.get();
        OutputTargetRuntime current = runtime.get();
        boolean acknowledged = !resyncPending
                && streamId.equals(current.lastAckedStreamId())
                && current.lastAckedSourceRevision() >= value.sourceRevision();
        if (acknowledged) {
            markLive();
            return;
        }
        // Each revision is transmitted at most once per connection; a missing ACK must not turn
        // into a resend storm. The next canonical revision supersedes it anyway.
        if (!resyncPending && value.sourceRevision() <= lastSentRevision) {
            evaluateAckLiveness();
            return;
        }
        // Socket-level backpressure: never queue a second full snapshot behind an unflushed one.
        if (connection.hasBufferedData()) {
            evaluateAckLiveness();
            return;
        }
        String json;
        try {
            json = ContractJson.snapshot(new SnapshotEnvelope(config.channelId(), streamId,
                    value.sourceRevision(), value.state(), value.presentation()));
        } catch (ContractViolationException ex) {
            // A data problem is not repaired by reconnecting. Skip this revision and keep the
            // transport open so the next canonical revision can recover on its own.
            setState(current.state() == OutputConnectionState.CONNECTED
                            ? OutputConnectionState.CONNECTED
                            : current.state(),
                    current.retryAttempt(), "Snapshot nicht publizierbar: " + safe(ex));
            return;
        }
        connection.send(json);
        resyncPending = false;
        lastSentRevision = value.sourceRevision();
        evaluateAckLiveness();
    }

    /**
     * Sends the start list only when this connection has not carried its generation yet: after a
     * handshake, and after an import. A clock telegram raises the canonical revision but not the
     * start-list generation, so the participant list is never retransmitted with it.
     *
     * <p>An absent start list is generation 0 and is delivered like any other, so a live server
     * whose bridge has none stops showing an older one.
     */
    private void deliverStartList(Client connection) {
        CanonicalStartList value = latestStartList.get();
        if (value.generation() == sentStartListGeneration) {
            return;
        }
        // Same backpressure rule as the snapshot: never queue behind an unflushed message.
        if (connection.hasBufferedData()) {
            return;
        }
        String json;
        try {
            json = ContractJson.startList(envelope(value));
        } catch (ContractViolationException ex) {
            // Reconnecting cannot repair a data problem. Record it, do not retry this generation,
            // and leave the transport open for the competition state and the next import.
            OutputTargetRuntime current = runtime.get();
            setState(current.state(), current.retryAttempt(),
                    "Startliste nicht publizierbar: " + safe(ex));
            sentStartListGeneration = value.generation();
            return;
        }
        connection.send(json);
        sentStartListGeneration = value.generation();
    }

    private StartListEnvelope envelope(CanonicalStartList value) {
        List<StartListRow> rows = value.entries().stream()
                .map(entry -> row(entry, value.release()))
                .toList();
        if (!value.hasCompetitionFile()) {
            // An export alone keeps the wire form of before #158, so an older live server can
            // still read it.
            return new StartListEnvelope(config.channelId(), streamId, value.generation(),
                    value.source().name(), value.sourceLabel(), rows);
        }
        // #158: the file of the entries and, if the tender data come from an earlier competition
        // file, that one as well.
        List<StartListSourceInfo> sources = new ArrayList<>();
        sources.add(new StartListSourceInfo(value.source().name(), value.sourceLabel(),
                value.importedAt() == null ? "" : value.importedAt().toString()));
        StartListOrigin origin = value.competitionInfoOrigin();
        if (origin != null && !origin.importedAt().equals(value.importedAt())) {
            sources.add(new StartListSourceInfo(origin.source().name(), origin.sourceLabel(),
                    origin.importedAt().toString()));
        }
        return new StartListEnvelope(config.channelId(), streamId, value.generation(),
                value.source().name(), value.sourceLabel(), rows, sources,
                value.competitionInfo());
    }

    /**
     * The canonical entry as the wire carries it; every value stays the text the source gave.
     *
     * <p>#199: of an entry with heat start times only released heats are published. A heat that is
     * not released stays in its place as {@code ""}, so the index remains {@code roundOrHeat}, and
     * {@code startTime} is {@code ""} while heat 1 is not released. Participant, bib and class are
     * always published. A start list without heats is not affected.
     */
    static StartListRow row(StartListEntry entry, HeatRelease release) {
        List<String> heats = entry.heatStartTimes();
        String startTime = entry.startTime();
        List<String> computed = new ArrayList<>(entry.computed());
        if (!heats.isEmpty()) {
            List<String> published = new ArrayList<>(heats.size());
            for (int heat = 0; heat < heats.size(); heat++) {
                published.add(release.isReleased(heat) ? heats.get(heat) : "");
            }
            heats = published;
            if (!release.isReleased(0)) {
                startTime = "";
                computed.remove("startTime");
            }
            if (published.stream().allMatch(String::isEmpty)) {
                computed.remove("heatStartTimes");
            }
        }
        return new StartListRow(entry.bib(), entry.className(), startTime,
                entry.lastName(), entry.firstName(), entry.club(), entry.association(),
                entry.course(), entry.birthYear(), entry.gender(), entry.nation(),
                entry.teamName(), entry.members(),
                computed.isEmpty() ? null : computed,
                heats.isEmpty() ? null : heats);
    }

    private void evaluateAckLiveness() {
        OutputTargetRuntime current = runtime.get();
        boolean pending = !streamId.equals(current.lastAckedStreamId())
                || lastSentRevision > current.lastAckedSourceRevision();
        if (!pending) {
            markLive();
            return;
        }
        if (System.nanoTime() - lastAckProgressNanos > ackStaleNanos) {
            setState(OutputConnectionState.STALE, current.retryAttempt(),
                    "Keine ACK-Bestätigung seit " + (ackStaleNanos / 1_000_000_000L) + " s");
        }
    }

    private void markLive() {
        runtime.updateAndGet(old -> old.state() == OutputConnectionState.CONNECTED && old.lastError() == null
                ? old
                : old.withState(OutputConnectionState.CONNECTED, 0, null));
    }

    private void setState(OutputConnectionState state, int retry, String error) {
        runtime.updateAndGet(old -> old.withState(state, retry, error));
    }

    private void awaitRetryDelay(long millis) {
        long deadline = System.nanoTime() + millis * 1_000_000L;
        synchronized (lifecycleSignal) {
            while (running.get()) {
                long remainingNanos = deadline - System.nanoTime();
                if (remainingNanos <= 0) {
                    return;
                }
                try {
                    lifecycleSignal.wait(Math.max(1L, remainingNanos / 1_000_000L));
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    private void awaitData() {
        synchronized (dataSignal) {
            try {
                dataSignal.wait(SEND_POLL_MILLIS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void wakeData() {
        synchronized (dataSignal) {
            dataSignal.notifyAll();
        }
    }

    private static String hostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception unknown) {
            return "";
        }
    }

    private static String safe(Exception ex) {
        String message = ex.getMessage();
        if (message == null) {
            return ex.getClass().getSimpleName();
        }
        return message.length() > MAX_ERROR_CHARS ? message.substring(0, MAX_ERROR_CHARS) : message;
    }

    private final class Client extends WebSocketClient {

        /** Set when the live server refused this key for want of an approval; shown as is. */
        private volatile String approvalRefusal;
        /** The last error the library reported for this connection. */
        private volatile String failure;
        /** Set when the live server refused this connection because another bridge writes. */
        private volatile boolean writerActive;
        private final CountDownLatch closed = new CountDownLatch(1);

        Client(URI uri, Map<String, String> headers) {
            super(uri, headers);
        }

        @Override
        public void onOpen(ServerHandshake handshake) {
            lastAckProgressNanos = System.nanoTime();
            // A live server that waits for approval also completes the handshake before it closes
            // with the reason; only the first ACK then proves that this bridge may write.
            if (runtime.get().state() != OutputConnectionState.AWAITING_APPROVAL) {
                setState(OutputConnectionState.CONNECTED, 0, null);
            }
            wakeData();
        }

        @Override
        public void onMessage(String text) {
            AckEnvelope ack;
            try {
                ack = ContractJson.readAck(text);
            } catch (Exception ex) {
                close(CloseFrame.PROTOCOL_ERROR, "Invalid ACK");
                return;
            }
            if (!config.channelId().equals(ack.channelId()) || !streamId.equals(ack.streamId())) {
                return;
            }
            lastAckProgressNanos = System.nanoTime();
            runtime.updateAndGet(old -> {
                boolean sameStream = streamId.equals(old.lastAckedStreamId());
                if (sameStream && ack.sourceRevision() < old.lastAckedSourceRevision()) {
                    return old;
                }
                return old.withAck(streamId, ack.sourceRevision());
            });
            wakeData();
        }

        @Override
        public void onClose(int code, String reason, boolean remote) {
            String id = BridgeKey.id(config.secret());
            if (code == CLOSE_APPROVAL_PENDING) {
                approvalRefusal = "Am Live Server freigeben: " + OutputTargetConfig.approvalHint(id);
            } else if (code == CLOSE_APPROVAL_REVOKED) {
                approvalRefusal = "Freigabe am Live Server entzogen; erneut freigeben mit "
                        + OutputTargetConfig.approvalHint(id);
            } else if (code == CLOSE_WRITER_ACTIVE) {
                writerActive = true;
            }
            closed.countDown();
            wakeData();
        }

        @Override
        public void onError(Exception ex) {
            failure = safe(ex);
            OutputTargetRuntime current = runtime.get();
            setState(current.state(), current.retryAttempt(), safe(ex));
        }
    }
}
