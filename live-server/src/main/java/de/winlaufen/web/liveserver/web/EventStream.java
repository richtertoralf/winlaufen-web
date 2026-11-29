package de.winlaufen.web.liveserver.web;

import com.sun.net.httpserver.HttpExchange;
import de.winlaufen.web.liveserver.state.PublishedStartList;
import de.winlaufen.web.liveserver.state.PublishedStartListStore;
import de.winlaufen.web.liveserver.state.PublishedState;
import de.winlaufen.web.liveserver.state.PublishedStateStore;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * {@code GET /api/v1/events} (#93): server-sent events for external consumers.
 *
 * <p>An event only says "read again". The state itself stays with {@code /api/v1/state} and
 * {@code /api/v1/startlist}; the events carry nothing but the revisions this live server already
 * publishes, so there is one read path and no second copy of the competition data. Nothing here
 * makes a statement about the competition: a consumer derives no start, finish or highlight from
 * an event.
 *
 * <p>Each connection keeps only the newest revision of each kind. A consumer that reads slowly
 * receives fewer, merged events instead of a backlog. A write that does not complete within the
 * write timeout ends the connection; the consumer reconnects, receives {@code hello} and reads
 * the state again.
 */
final class EventStream implements AutoCloseable {

    static final String PATH = "/api/v1/events";
    /** Same sign-of-life interval as the browser WebSocket. */
    static final long PING_MILLIS = LiveWebSocketServer.BROWSER_KEEPALIVE_MILLIS;
    static final long WRITE_TIMEOUT_MILLIS = 10_000;
    /** How long a consumer waits before reconnecting after the stream ended. */
    static final int RETRY_MILLIS = 1_000;

    private final PublishedStateStore store;
    private final PublishedStartListStore startLists;
    private final long pingMillis;
    private final long writeTimeoutNanos;
    private final Set<Subscriber> subscribers = ConcurrentHashMap.newKeySet();
    private final ScheduledExecutorService watchdog = Executors.newSingleThreadScheduledExecutor(
            runnable -> Thread.ofPlatform().name("live-events-watchdog").daemon().unstarted(runnable));
    private volatile boolean closed;

    EventStream(PublishedStateStore store, PublishedStartListStore startLists) {
        this(store, startLists, PING_MILLIS, WRITE_TIMEOUT_MILLIS);
    }

    /** Test seam: short intervals instead of the production ones. */
    EventStream(PublishedStateStore store, PublishedStartListStore startLists, long pingMillis,
                long writeTimeoutMillis) {
        this.store = store;
        this.startLists = startLists;
        this.pingMillis = pingMillis;
        this.writeTimeoutNanos = TimeUnit.MILLISECONDS.toNanos(writeTimeoutMillis);
        store.addListener(value -> wakeAll());
        startLists.addListener(value -> wakeAll());
        long check = Math.max(10, Math.min(1_000, writeTimeoutMillis / 4));
        watchdog.scheduleWithFixedDelay(this::endStuckWrites, check, check, TimeUnit.MILLISECONDS);
    }

    /** Answers one request and keeps it open until the consumer leaves or the stream ends. */
    void serve(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "text/event-stream; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-cache");
        // Tells a reverse proxy such as nginx not to buffer the stream.
        exchange.getResponseHeaders().set("X-Accel-Buffering", "no");
        exchange.sendResponseHeaders(200, 0);
        stream(exchange.getResponseBody());
    }

    /** The stream itself, on any output; returns when the consumer is gone or the stream ends. */
    void stream(OutputStream out) {
        Subscriber subscriber = new Subscriber(Thread.currentThread());
        subscribers.add(subscriber);
        try {
            PublishedState state = store.get();
            PublishedStartList startList = startLists.get();
            subscriber.write(out, "retry: " + RETRY_MILLIS + "\n"
                    + event("hello", PublicJson.eventHello(store.channelId(), state, startList)));
            long sentState = state.publicationRevision();
            long sentStartList = startList.publicationRevision();
            while (!closed) {
                long quiet = System.nanoTime() - subscriber.lastWrite;
                long wait = pingMillis - TimeUnit.NANOSECONDS.toMillis(quiet);
                if (wait > 0) {
                    subscriber.await(wait);
                }
                if (closed) {
                    break;
                }
                StringBuilder events = new StringBuilder();
                PublishedState nextState = store.get();
                if (nextState.publicationRevision() > sentState) {
                    events.append(event("state", PublicJson.eventState(nextState)));
                    sentState = nextState.publicationRevision();
                }
                PublishedStartList nextStartList = startLists.get();
                if (nextStartList.publicationRevision() > sentStartList) {
                    events.append(event("startlist", PublicJson.eventStartList(nextStartList)));
                    sentStartList = nextStartList.publicationRevision();
                }
                if (!events.isEmpty()) {
                    subscriber.write(out, events.toString());
                } else if (System.nanoTime() - subscriber.lastWrite
                        >= TimeUnit.MILLISECONDS.toNanos(pingMillis)) {
                    subscriber.write(out, ": ping\n\n");
                }
            }
        } catch (IOException | InterruptedException ended) {
            // The consumer left, or a write was cut off by the watchdog. It reconnects on its own.
        } finally {
            subscribers.remove(subscriber);
            Thread.interrupted();   // a watchdog interrupt must not outlive this request
        }
    }

    int subscriberCount() {
        return subscribers.size();
    }

    private static String event(String name, String data) {
        return "event: " + name + "\ndata: " + data + "\n\n";
    }

    private void wakeAll() {
        subscribers.forEach(Subscriber::wake);
    }

    /**
     * A blocked write would otherwise hold its connection until TCP gives up. Interrupting the
     * thread closes the channel and ends the blocked write at once.
     */
    private void endStuckWrites() {
        long now = System.nanoTime();
        for (Subscriber subscriber : subscribers) {
            long started = subscriber.writeStarted;
            if (started != 0 && now - started > writeTimeoutNanos) {
                subscriber.thread.interrupt();
            }
        }
    }

    @Override
    public void close() {
        closed = true;
        wakeAll();
        watchdog.shutdownNow();
    }

    private static final class Subscriber {
        final Thread thread;
        /** Holds at most one pending wake-up: several publications in a row become one look. */
        private final Semaphore pending = new Semaphore(0);
        volatile long writeStarted;
        volatile long lastWrite = System.nanoTime();

        Subscriber(Thread thread) {
            this.thread = thread;
        }

        void wake() {
            if (pending.availablePermits() == 0) {
                pending.release();
            }
        }

        void await(long millis) throws InterruptedException {
            if (pending.tryAcquire(millis, TimeUnit.MILLISECONDS)) {
                pending.drainPermits();
            }
        }

        void write(OutputStream out, String text) throws IOException {
            writeStarted = System.nanoTime();
            try {
                out.write(text.getBytes(StandardCharsets.UTF_8));
                out.flush();
            } finally {
                writeStarted = 0;
            }
            lastWrite = System.nanoTime();
        }
    }
}
