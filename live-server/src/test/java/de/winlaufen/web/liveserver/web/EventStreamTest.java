package de.winlaufen.web.liveserver.web;

import de.winlaufen.web.liveserver.state.PublishedStartListStore;
import de.winlaufen.web.liveserver.state.PublishedStartListStoreTest;
import de.winlaufen.web.liveserver.state.PublishedStateStore;
import de.winlaufen.web.liveserver.state.PublishedStateStoreTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * #93: the event stream tells a consumer when to read again, and nothing else. REST stays the only
 * source of the state.
 */
class EventStreamTest {

    private final PublishedStateStore states = new PublishedStateStore("local");
    private final PublishedStartListStore startLists = new PublishedStartListStore("local");
    private PublicHttpServer server;
    private EventStream stream;

    @AfterEach
    void stop() {
        if (server != null) {
            server.close();
        }
        if (stream != null) {
            stream.close();
        }
    }

    @Test
    void aConsumerGetsHelloAndThenAnEventPerPublication() throws Exception {
        server = new PublicHttpServer("127.0.0.1", 0, 44441, states, startLists);
        server.start();
        HttpResponse<InputStream> response = open();
        assertEquals(200, response.statusCode());
        assertEquals("text/event-stream; charset=utf-8",
                response.headers().firstValue("Content-Type").orElse(null));
        assertEquals("no-cache", response.headers().firstValue("Cache-Control").orElse(null));
        assertEquals("no", response.headers().firstValue("X-Accel-Buffering").orElse(null));

        try (BufferedReader lines = reader(response.body())) {
            assertEquals("retry: 1000", lines.readLine());
            Event hello = next(lines);
            assertEquals("hello", hello.name);
            assertEquals("{\"apiVersion\":1,\"channelId\":\"local\",\"streamId\":null,\"publicationRevision\":0,"
                    + "\"sourceRevision\":-1,\"startList\":{\"publicationRevision\":0,\"generation\":0}}", hello.data);

            states.accept(PublishedStateStoreTest.snapshot("stream-a", 7, "10:00:01"));
            Event state = next(lines);
            assertEquals("state", state.name);
            assertEquals("{\"publicationRevision\":1,\"sourceRevision\":7,\"streamId\":\"stream-a\"}", state.data);

            startLists.accept(PublishedStartListStoreTest.envelope("stream-a", 1, "1", "2"));
            Event startList = next(lines);
            assertEquals("startlist", startList.name);
            assertEquals("{\"publicationRevision\":1,\"generation\":1,\"originStreamId\":\"stream-a\"}",
                    startList.data);

            // A lost bridge link changes the published state, so it is an event, too.
            states.ingestDisconnected();
            Event disconnected = next(lines);
            assertEquals("state", disconnected.name);
            assertTrue(disconnected.data.startsWith("{\"publicationRevision\":2,"), disconnected.data);
        }
    }

    @Test
    void closingTheServerEndsTheStream() throws Exception {
        server = new PublicHttpServer("127.0.0.1", 0, 44441, states, startLists);
        server.start();
        try (BufferedReader lines = reader(open().body())) {
            assertEquals("retry: 1000", lines.readLine());
            assertEquals("hello", next(lines).name);
            server.close();
            try {
                assertNull(drain(lines), "the stream ends instead of waiting for its next write");
            } catch (IOException ended) {
                // The client may also see the closed connection as an error; either way it ended.
            }
        }
        server = null;
    }

    @Test
    void aQuietStreamSendsASignOfLife() throws Exception {
        stream = new EventStream(states, startLists, 50, 10_000);
        PipedInputStream in = new PipedInputStream(1 << 16);
        PipedOutputStream out = new PipedOutputStream(in);
        Thread serving = Thread.ofVirtual().start(() -> stream.stream(out));
        try (BufferedReader lines = reader(in)) {
            assertEquals("retry: 1000", lines.readLine());
            assertEquals("hello", next(lines).name);
            assertEquals(": ping", lines.readLine());
        } finally {
            stream.close();
            serving.join(2_000);
        }
    }

    @Test
    void aBurstEndsWithTheNewestRevisionWithoutABacklog() throws Exception {
        stream = new EventStream(states, startLists, 10_000, 10_000);
        PipedInputStream in = new PipedInputStream(1 << 16);
        PipedOutputStream out = new PipedOutputStream(in);
        Thread serving = Thread.ofVirtual().start(() -> stream.stream(out));
        try (BufferedReader lines = reader(in)) {
            assertEquals("retry: 1000", lines.readLine());
            assertEquals("hello", next(lines).name);
            for (int revision = 1; revision <= 50; revision++) {
                states.accept(PublishedStateStoreTest.snapshot("stream-a", revision, "10:00:01"));
            }
            List<String> seen = new ArrayList<>();
            String last;
            do {
                Event event = next(lines);
                assertEquals("state", event.name);
                last = event.data;
                seen.add(last);
            } while (!last.startsWith("{\"publicationRevision\":50,"));
            assertTrue(seen.size() <= 50, "never more events than publications");
        } finally {
            stream.close();
            serving.join(2_000);
        }
    }

    @Test
    void aWriteThatBlocksIsCutOffAndTheConsumerForgotten() throws Exception {
        stream = new EventStream(states, startLists, 10_000, 100);
        CountDownLatch writing = new CountDownLatch(1);
        OutputStream stuck = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                write(new byte[]{(byte) b}, 0, 1);
            }

            @Override
            public void write(byte[] b, int off, int len) throws IOException {
                writing.countDown();
                try {
                    Thread.sleep(60_000);   // a consumer that stopped reading
                } catch (InterruptedException cut) {
                    throw new InterruptedIOException("cut off");
                }
            }
        };
        Thread serving = Thread.ofVirtual().start(() -> stream.stream(stuck));
        assertTrue(writing.await(2, TimeUnit.SECONDS));
        serving.join(5_000);
        assertFalse(serving.isAlive(), "the blocked write was ended");
        assertEquals(0, stream.subscriberCount());
    }

    @Test
    void aConsumerThatLeftIsForgotten() throws Exception {
        stream = new EventStream(states, startLists, 10_000, 10_000);
        OutputStream gone = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw new IOException("Broken pipe");
            }
        };
        Thread serving = Thread.ofVirtual().start(() -> stream.stream(gone));
        serving.join(2_000);
        assertFalse(serving.isAlive());
        assertEquals(0, stream.subscriberCount());
    }

    private HttpResponse<InputStream> open() throws Exception {
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + EventStream.PATH))
                        .GET().build(),
                HttpResponse.BodyHandlers.ofInputStream());
    }

    private static BufferedReader reader(InputStream in) {
        return new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
    }

    /** The next named event; sign-of-life comments in between are skipped. */
    private static Event next(BufferedReader lines) throws IOException {
        String name = null;
        String data = null;
        String line;
        while ((line = lines.readLine()) != null) {
            if (line.startsWith("event: ")) {
                name = line.substring(7);
            } else if (line.startsWith("data: ")) {
                data = line.substring(6);
            } else if (line.isEmpty() && name != null) {
                return new Event(name, data);
            }
        }
        throw new IOException("stream ended");
    }

    /** Reads to the end; returns the last line, or {@code null} once the stream is over. */
    private static String drain(BufferedReader lines) throws IOException {
        String line;
        do {
            line = lines.readLine();
        } while (line != null && (line.isEmpty() || line.startsWith(":")));
        return line;
    }

    private record Event(String name, String data) { }
}
