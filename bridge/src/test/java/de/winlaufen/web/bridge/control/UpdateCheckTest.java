package de.winlaufen.web.bridge.control;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #13: whether Bridge Control offers a newer release, and what it says when it cannot know. */
class UpdateCheckTest {

    @Test
    void namesANewerReleaseAndOnlyANewerOne() {
        UpdateCheck newer = new UpdateCheck("0.5.2", () -> "v0.5.3");
        newer.check();
        assertEquals(new UpdateCheck.View("0.5.2", "0.5.3", "AVAILABLE", false), newer.current());

        UpdateCheck same = new UpdateCheck("0.5.2", () -> "v0.5.2");
        same.check();
        assertEquals("CURRENT", same.current().state());

        UpdateCheck older = new UpdateCheck("0.6.0", () -> "v0.5.9");
        older.check();
        assertEquals("CURRENT", older.current().state(), "an older release is never offered");
    }

    @Test
    void aCheckThatWasNotPossibleIsNeverReportedAsCurrent() {
        UpdateCheck offline = new UpdateCheck("0.5.2", () -> null);
        assertEquals("UNKNOWN", offline.current().state(), "nothing is claimed before the first answer");
        offline.check();
        assertEquals(new UpdateCheck.View("0.5.2", null, "FAILED", false), offline.current());

        UpdateCheck odd = new UpdateCheck("0.5.2", () -> "nightly");
        odd.check();
        assertEquals("FAILED", odd.current().state(), "an unexpected tag is no answer");

        UpdateCheck broken = new UpdateCheck("0.5.2", () -> { throw new IllegalStateException("kaputt"); });
        broken.check();
        assertEquals("FAILED", broken.current().state());
    }

    @Test
    void comparesReleasesNumerically() {
        assertTrue(UpdateCheck.newer("0.5.10", "0.5.9"));
        assertTrue(UpdateCheck.newer("1.0.0", "0.9.9"));
        assertFalse(UpdateCheck.newer("0.5.2", "0.5.2"));
        assertFalse(UpdateCheck.newer(null, "0.5.2"), "unknown is never newer");
        assertFalse(UpdateCheck.newer("0.5.3", null), "an unknown installed version is not judged");
    }

    @Test
    void aDisabledCheckNeverAsksAndStaysUnknown() {
        UpdateCheck disabled = UpdateCheck.disabled();
        assertEquals("UNKNOWN", disabled.view().state());
        assertEquals("UNKNOWN", disabled.view().state());
    }

    @Test
    void aRequestFromBridgeControlHoldsForOneMinuteAndOnlyUnderWindows() {
        long[] now = {0};
        UpdateCheck windows = new UpdateCheck("0.5.2", null, true, () -> now[0]);
        assertFalse(windows.current().requestPending(), "nothing requested yet");
        windows.request();
        assertTrue(windows.current().requestPending());
        now[0] = java.util.concurrent.TimeUnit.SECONDS.toNanos(60);
        assertTrue(windows.current().requestPending(), "still within the minute");
        now[0] = java.util.concurrent.TimeUnit.SECONDS.toNanos(61);
        assertFalse(windows.current().requestPending(), "it expires by time alone; reading changes nothing");

        UpdateCheck linux = new UpdateCheck("0.5.2", null, false, () -> now[0]);
        linux.request();
        assertFalse(linux.acceptsRequests());
        assertFalse(linux.current().requestPending(), "under Linux the dialog names the command instead");
    }

    @Test
    void knowsTheVersionItWasBuiltFrom() {
        assertEquals(System.getProperty("product.version"), UpdateCheck.installedVersion(),
                "the filtered version file carries the Maven project version");
    }

    @Test
    void asksOnlyTheOfficialRepositoryForItsLatestPublishedRelease() {
        assertEquals("https://api.github.com/repos/richtertoralf/winlaufen-web/releases/latest",
                UpdateCheck.LATEST_RELEASE.toString(), "releases/latest leaves out drafts and pre-releases");
    }

    @Test
    void needsNoModuleTheReducedRuntimeOfThePackagesLacks() throws Exception {
        var root = java.nio.file.Path.of("").toAbsolutePath();
        if (!java.nio.file.Files.isDirectory(root.resolve("bridge"))) {
            root = root.getParent();
        }
        try (var paths = java.nio.file.Files.walk(root.resolve("bridge/src/main/java"))) {
            for (var path : paths.filter(file -> file.toString().endsWith(".java")).toList()) {
                assertFalse(java.nio.file.Files.readString(path).contains("import java.net.http."),
                        path + ": jlink builds the runtime of the packages without java.net.http");
            }
        }
    }
}
