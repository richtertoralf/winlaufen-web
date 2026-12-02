package de.winlaufen.web.bridge.control;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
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
 * Under Windows it also holds the short-lived request from Bridge Control (Weg B): a mark without
 * content that the operator confirmed the update at this computer, read by the command.
 *
 * <p>Only {@code java.base}: the runtime of the packages is built by jlink without
 * {@code java.net.http} (installer/common/build-dist.sh), so the request uses
 * {@link HttpURLConnection}.
 */
public final class UpdateCheck {

    /**
     * {@code state}: {@code UNKNOWN} before the first answer (or without checking at all),
     * {@code CURRENT}, {@code AVAILABLE} or {@code FAILED} when the last check was not possible.
     * {@code latest}: newest release from the last successful check, otherwise {@code null}.
     * {@code requestPending}: Bridge Control requested the update less than a minute ago.
     */
    public record View(String installed, String latest, String state, boolean requestPending) { }

    static final URI LATEST_RELEASE = URI.create("https://api.github.com/repos/richtertoralf/winlaufen-web/releases/latest");
    private static final Pattern VERSION = Pattern.compile("v?(\\d+)\\.(\\d+)\\.(\\d+)");
    private static final long SUCCESS_INTERVAL_NANOS = TimeUnit.HOURS.toNanos(6);
    private static final long FAILURE_INTERVAL_NANOS = TimeUnit.MINUTES.toNanos(30);
    /** Long enough for the browser's question, short enough that a late call finds nothing. */
    static final long REQUEST_VALID_NANOS = TimeUnit.SECONDS.toNanos(60);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final String installed;
    private final Supplier<String> latestRelease;
    private final boolean acceptsRequests;
    private final LongSupplier clock;
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile String latest;
    private volatile boolean checked;
    private volatile boolean failed;
    private volatile boolean attempted;
    private volatile long attemptedAt;
    private volatile boolean requested;
    private volatile long requestedAt;

    public UpdateCheck() {
        this(installedVersion(), UpdateCheck::fetchLatestRelease,
                HostPlatform.WINDOWS.equals(HostPlatform.current()), System::nanoTime);
    }

    /** No check at all, for surfaces without internet access such as the tests of other parts. */
    static UpdateCheck disabled() {
        return new UpdateCheck(installedVersion(), null);
    }

    /** For tests: a fixed installed version and a fixed answer instead of the internet. */
    UpdateCheck(String installed, Supplier<String> latestRelease) {
        this(installed, latestRelease, false, System::nanoTime);
    }

    /**
     * {@code acceptsRequests}: only under Windows starts a command from the browser (Weg B); under
     * Linux the dialog names the command instead. {@code clock}: {@link System#nanoTime()}.
     */
    UpdateCheck(String installed, Supplier<String> latestRelease, boolean acceptsRequests, LongSupplier clock) {
        this.installed = installed;
        this.latestRelease = latestRelease;
        this.acceptsRequests = acceptsRequests;
        this.clock = clock;
    }

    /** Whether Bridge Control may request the update here at all. */
    boolean acceptsRequests() {
        return acceptsRequests;
    }

    /**
     * The signed-in operator confirmed the update in Bridge Control at this computer. Only marks
     * that for {@link #REQUEST_VALID_NANOS}; nothing is started or executed here.
     */
    void request() {
        if (acceptsRequests) {
            requestedAt = clock.getAsLong();
            requested = true;
        }
    }

    private boolean requestPending() {
        return requested && clock.getAsLong() - requestedAt <= REQUEST_VALID_NANOS;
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
        boolean pending = requestPending();
        if (failed) {
            return new View(installed, null, "FAILED", pending);
        }
        if (!checked) {
            return new View(installed, null, "UNKNOWN", pending);
        }
        String newest = latest;
        return new View(installed, newest, newer(newest, installed) ? "AVAILABLE" : "CURRENT", pending);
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
        } catch (RuntimeException | LinkageError ex) {
            // A missing class in a reduced runtime is a failed check, never an endless "unknown".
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
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) LATEST_RELEASE.toURL().openConnection();
            connection.setConnectTimeout(5_000);
            connection.setReadTimeout(10_000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", "winlaufen-web-update");
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            if (connection.getResponseCode() != 200) {
                return null;
            }
            try (InputStream in = connection.getInputStream()) {
                JsonNode tag = JSON.readTree(in.readNBytes(1024 * 1024)).get("tag_name");
                return tag == null ? null : tag.asText();
            }
        } catch (IOException ex) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
