package de.winlaufen.web.bridge.output;

import de.winlaufen.web.bridge.config.OutputTargetConfig;
import de.winlaufen.web.bridge.startlist.CanonicalStartList;
import de.winlaufen.web.bridge.startlist.StartListStore;
import de.winlaufen.web.bridge.state.CanonicalSnapshot;
import de.winlaufen.web.bridge.state.CanonicalStateStore;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * Owns one adapter per configured output target and fans the canonical state out to all of them.
 *
 * <p>Reconfiguration is incremental: unchanged targets keep their connection, ACK state and retry
 * counter. There is no global "reconnect everything" step and no shared queue.
 */
public final class OutputTargetManager implements AutoCloseable {

    private final CanonicalStateStore store;
    private final StartListStore startLists;
    private final AdapterFactory factory;
    private final Object lifecycle = new Object();
    private final AutoCloseable subscription;
    private final AutoCloseable startListSubscription;

    /** Immutable snapshot of the active adapters; read lock-free by the source thread. */
    private volatile List<LiveOutputAdapter> active = List.of();
    private Map<String, Entry> entries = new LinkedHashMap<>();
    private boolean started;
    private boolean closed;
    /** The stream every adapter publishes in; replaced only by {@link #newStream}. */
    private String streamId;

    private record Entry(OutputTargetConfig config, LiveOutputAdapter adapter) { }

    /** Creates the adapter of one target for one stream. */
    @FunctionalInterface
    interface AdapterFactory {
        LiveOutputAdapter create(OutputTargetConfig config, String streamId, CanonicalSnapshot initial);
    }

    /** What changes while no target publishes: the canonical state and the start list. */
    @FunctionalInterface
    public interface StreamChange {
        void apply() throws IOException;
    }

    public OutputTargetManager(List<OutputTargetConfig> configs, String streamId,
                               CanonicalStateStore store, StartListStore startLists) {
        this(configs, streamId, store, startLists, (AdapterFactory) WebSocketOutputAdapter::new);
    }

    /** Test seam for adapters that do not depend on the stream id. */
    OutputTargetManager(List<OutputTargetConfig> configs, String streamId, CanonicalStateStore store,
                        StartListStore startLists,
                        BiFunction<OutputTargetConfig, CanonicalSnapshot, LiveOutputAdapter> factory) {
        this(configs, streamId, store, startLists,
                (AdapterFactory) (config, stream, initial) -> factory.apply(config, initial));
    }

    OutputTargetManager(List<OutputTargetConfig> configs, String streamId, CanonicalStateStore store,
                        StartListStore startLists, AdapterFactory factory) {
        this.store = store;
        this.startLists = startLists;
        this.factory = factory;
        this.streamId = streamId;
        reconfigure(configs);
        this.subscription = store.addListener(this::publish);
        this.startListSubscription = startLists.addListener(this::publishStartList);
    }

    public void start() {
        List<LiveOutputAdapter> toStart;
        synchronized (lifecycle) {
            if (closed) {
                return;
            }
            started = true;
            toStart = List.copyOf(active);
        }
        toStart.forEach(LiveOutputAdapter::start);
    }

    /**
     * Applies a new target list without disturbing targets whose configuration is unchanged.
     * Removed targets are closed after they have been detached from the fan-out.
     */
    public void reconfigure(List<OutputTargetConfig> configs) {
        List<LiveOutputAdapter> obsolete = new ArrayList<>();
        List<LiveOutputAdapter> fresh = new ArrayList<>();
        boolean startFresh;
        synchronized (lifecycle) {
            if (closed) {
                return;
            }
            Map<String, Entry> previous = entries;
            Map<String, Entry> next = new LinkedHashMap<>();
            CanonicalSnapshot initial = store.get();
            for (OutputTargetConfig config : configs) {
                Entry existing = previous.get(config.id());
                if (existing != null && existing.config().equals(config)) {
                    next.put(config.id(), existing);
                    continue;
                }
                LiveOutputAdapter adapter = factory.create(config, streamId, initial);
                // A new target starts out knowing the current start list, so it publishes the
                // real one on its first connection instead of an absent one.
                adapter.publishStartList(startLists.current());
                next.put(config.id(), new Entry(config, adapter));
                fresh.add(adapter);
            }
            for (Map.Entry<String, Entry> item : previous.entrySet()) {
                Entry retained = next.get(item.getKey());
                if (retained == null || retained.adapter() != item.getValue().adapter()) {
                    obsolete.add(item.getValue().adapter());
                }
            }
            entries = next;
            active = next.values().stream().map(Entry::adapter).toList();
            startFresh = started;
        }
        if (startFresh) {
            fresh.forEach(LiveOutputAdapter::start);
        }
        obsolete.forEach(OutputTargetManager::closeQuietly);
    }

    /**
     * #166: begins a new stream for every target, for the operator's new competition.
     *
     * <p>The current adapters are detached and closed first, so a live server sees one writer at a
     * time and nothing of the previous competition goes out in the new stream. {@code change}
     * runs while no target can publish. Every target then gets a new adapter in the stream
     * {@code newStreamId}, starting from the state and start list {@code change} left behind,
     * exactly as on a new connection. If {@code change} fails, the targets continue with fresh
     * adapters in the previous stream and the failure is passed on.
     */
    public void newStream(String newStreamId, StreamChange change) throws IOException {
        List<LiveOutputAdapter> fresh = new ArrayList<>();
        IOException failure = null;
        boolean startFresh;
        synchronized (lifecycle) {
            if (closed) {
                return;
            }
            List<LiveOutputAdapter> retired = List.copyOf(active);
            active = List.of();
            retired.forEach(OutputTargetManager::closeQuietly);
            try {
                change.apply();
                streamId = newStreamId;
            } catch (IOException ex) {
                failure = ex;
            }
            CanonicalSnapshot initial = store.get();
            Map<String, Entry> rebuilt = new LinkedHashMap<>();
            for (Entry entry : entries.values()) {
                LiveOutputAdapter adapter = factory.create(entry.config(), streamId, initial);
                adapter.publishStartList(startLists.current());
                rebuilt.put(entry.config().id(), new Entry(entry.config(), adapter));
                fresh.add(adapter);
            }
            entries = rebuilt;
            active = List.copyOf(fresh);
            startFresh = started;
        }
        if (startFresh) {
            fresh.forEach(LiveOutputAdapter::start);
        }
        // A telegram may have changed the state between creating and attaching the adapters.
        CanonicalSnapshot latest = store.get();
        fresh.forEach(adapter -> adapter.publish(latest));
        if (failure != null) {
            throw failure;
        }
    }

    /** The stream the targets currently publish in. */
    public String streamId() {
        synchronized (lifecycle) {
            return streamId;
        }
    }

    public List<OutputTargetRuntime> runtimes() {
        return active.stream().map(LiveOutputAdapter::runtime).toList();
    }

    private void publish(CanonicalSnapshot snapshot) {
        for (LiveOutputAdapter adapter : active) {
            adapter.publish(snapshot);
        }
    }

    /** Every configured target gets the same start list; there is no special case for LOCAL. */
    private void publishStartList(CanonicalStartList startList) {
        for (LiveOutputAdapter adapter : active) {
            adapter.publishStartList(startList);
        }
    }

    @Override
    public void close() {
        List<LiveOutputAdapter> toClose;
        synchronized (lifecycle) {
            if (closed) {
                return;
            }
            closed = true;
            toClose = List.copyOf(active);
            active = List.of();
            entries = new LinkedHashMap<>();
        }
        try {
            subscription.close();
        } catch (Exception ignored) {
            // The store only removes a listener; failure here must not block shutdown.
        }
        try {
            startListSubscription.close();
        } catch (Exception ignored) {
            // Same: removing a listener must never prevent a clean shutdown.
        }
        toClose.forEach(OutputTargetManager::closeQuietly);
    }

    private static void closeQuietly(LiveOutputAdapter adapter) {
        try {
            adapter.close();
        } catch (RuntimeException ignored) {
            // One misbehaving adapter must not prevent the others from shutting down.
        }
    }
}
