package de.winlaufen.web.liveserver;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #87: the hint to approve a bridge names the command of the platform the live server runs on. */
class BridgeApprovalCommandTest {

    @Test
    void linuxNamesTheAdministrationCommand() {
        assertEquals("winlaufen-web --approve", BridgeApprovalCommand.howToApprove("Linux"));
    }

    @Test
    void windowsCallsTheLiveServerItself() {
        String windows = BridgeApprovalCommand.howToApprove("Windows 11");
        assertTrue(windows.contains("--approve"), windows);
        assertTrue(windows.contains("PowerShell als Administrator"), windows);
        assertTrue(windows.contains("INSTALLATION.md"), windows);
        assertFalse(windows.contains("winlaufen-web --"), "Windows has no administration command: " + windows);
    }
}
