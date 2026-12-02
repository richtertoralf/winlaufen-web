package de.winlaufen.web.bridge.control;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Whether a newer regular release of Sprecher-Web exists (#13).
 *
 * <p>Asks the official repository for its latest published release: when Bridge Control is first
 * opened, then every six hours, after a failed attempt again after half an hour. Never on every
 * status request, never blocking it, with a short time limit. Without internet the local competition
 * runs on unaffected; a check that was not possible is reported as such and never as "aktuell".
 *
 * <p>This only reads. Downloading, checking and installing stay with the existing upgrade of the
 * command {@code winlaufen-web --upgrade} and the installers; nothing of that is repeated here.
 */
public final class UpdateCheck {

    /**
     * {@code state}: {@code UNKNOWN} before the first answer (or without checking at all),
     * {@code CURRENT}, {@code AVAILABLE} or {@code FAILED} when the last check was not possible.
     * {@code latest}: newest release from the last successful check, otherwise {@code null}.
     */
    public record View(String installed, String latest, String state) { }

    static final URI LATEST_RELEASE = URI.create("https://api.github.com/repos/richtertoralf/winlaufen-web/releases/latest");
    private static final Pattern VERSION = Pattern.compile("v?(\\d+)\\.(\\d+)\\.(\\d+)");
    private static final long SUCCESS_INTERVAL_NANOS = TimeUnit.HOURS.toNanos(6);
    private static final long FAILURE_INTERVAL_NANOS = TimeUnit.MINUTES.toNanos(30);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final String installed;
    private final Supplier<String> latestRelease;
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile String latest;
    private volatile boolean checked;
    private volatile boolean failed;
    private volatile boolean attempted;
    private volatile long attemptedAt;

    public UpdateCheck() {
        this(installedVersion(), UpdateCheck::fetchLatestRelease);
    }

    /** No check at all, for surfaces without internet access such as the tests of other parts. */
    static UpdateCheck disabled() {
        return new UpdateCheck(installedVersion(), null);
    }

    /** For tests: a fixed installed version and a fixed answer instead of the internet. */
    UpdateCheck(String installed, Supplier<String> latestRelease) {
        this.installed = installed;
        this.latestRelease = latestRelease;
    }

    /** The last known answer; starts a check in the background when one is due. */
    public View view() {
        if (latestRelease == null) {
            return current();
        }
        long now = System.nanoTime();
        long interval = checked && !failed ? SUCCESS_INTERVAL_NANOS : FAILURE_INTERVAL_NANOS;
        if ((!attempted || now - attemptedAt > interval) && running.compareAndSet(false, true)) {
            attempted = true;
            attemptedAt = now;
            Thread.ofVirtual().name("update-check").start(this::check);
        }
        return current();
    }

    View current() {
        if (failed) {
            return new View(installed, null, "FAILED");
        }
        if (!checked) {
            return new View(installed, null, "UNKNOWN");
        }
        String newest = latest;
        return new View(installed, newest, newer(newest, installed) ? "AVAILABLE" : "CURRENT");
    }

    /** One check, synchronous; {@link #view()} runs it in the background. */
    void check() {
        try {
            String tag = latestRelease.get();
            if (tag != null && VERSION.matcher(tag).matches()) {
                latest = tag.startsWith("v") ? tag.substring(1) : tag;
                checked = true;
                failed = false;
            } else {
                failed = true;
            }
        } catch (RuntimeException ex) {
            failed = true;
        } finally {
            running.set(false);
        }
    }

    /** Whether {@code candidate} is a higher release than {@code installed}; unknown is never newer. */
    static boolean newer(String candidate, String installed) {
        int[] a = parse(candidate);
        int[] b = parse(installed);
        if (a == null || b == null) {
            return false;
        }
        for (int i = 0; i < 3; i++) {
            if (a[i] != b[i]) {
                return a[i] > b[i];
            }
        }
        return false;
    }

    private static int[] parse(String version) {
        if (version == null) {
            return null;
        }
        Matcher matcher = VERSION.matcher(version.strip());
        if (!matcher.matches()) {
            return null;
        }
        return new int[]{Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)),
                Integer.parseInt(matcher.group(3))};
    }

    /** The Maven project version this bridge was built from. */
    static String installedVersion() {
        Properties properties = new Properties();
        try (InputStream in = UpdateCheck.class.getResourceAsStream("/bridge-version.properties")) {
            if (in != null) {
                properties.load(in);
            }
        } catch (IOException ex) {
            return null;
        }
        String value = properties.getProperty("version");
        return value == null || value.contains("${") ? null : value.strip();
    }

    /** The tag of the latest published release; {@code null} when it cannot be read. */
    private static String fetchLatestRelease() {
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                    .followRedirects(HttpClient.Redirect.NORMAL).build();
            HttpRequest request = HttpRequest.newBuilder(LATEST_RELEASE).timeout(Duration.ofSeconds(10))
                    .header("User-Agent", "winlaufen-web-update")
                    .header("Accept", "application/vnd.github+json")
                    .GET().build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                return null;
            }
            JsonNode tag = JSON.readTree(response.body()).get("tag_name");
            return tag == null ? null : tag.asText();
        } catch (IOException ex) {
            return null;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return null;
        }
    }
}
