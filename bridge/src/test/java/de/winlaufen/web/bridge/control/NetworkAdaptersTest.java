package de.winlaufen.web.bridge.control;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #126: what the bridge reads from the operating system for the result addresses. */
class NetworkAdaptersTest {

    @Test
    void readsTheWindowsProfileOfEachAddress() {
        String output = "﻿192.168.1.30\tPublic\tWLAN\r\n"
                + "10.0.0.5\tPrivate\tEthernet 2\r\n"
                + "172.16.0.9\tDomainAuthenticated\tFirma\r\n"
                + "WARNUNG: irgendetwas\r\n"
                + "\r\n";

        assertEquals(Map.of(
                "192.168.1.30", new NetworkAdapters.WindowsProfile("WLAN", true),
                "10.0.0.5", new NetworkAdapters.WindowsProfile("Ethernet 2", false),
                "172.16.0.9", new NetworkAdapters.WindowsProfile("Firma", false)),
                NetworkAdapters.parseWindowsProfiles(output),
                "a byte order mark, other lines and empty lines are ignored");
        assertEquals(Map.of(), NetworkAdapters.parseWindowsProfiles(""));
    }

    @Test
    void theProfileQueryIsAFixedScriptWithoutInput() {
        assertTrue(NetworkAdapters.PROFILE_SCRIPT.contains("Get-NetConnectionProfile"));
        assertTrue(NetworkAdapters.PROFILE_SCRIPT.contains("-AddressFamily IPv4"));
        assertFalse(NetworkAdapters.PROFILE_SCRIPT.contains("%s"), "nothing is inserted into the script");
        assertFalse(NetworkAdapters.PROFILE_SCRIPT.contains("\""),
                "ProcessBuilder does not escape inner double quotes under Windows; PowerShell would lose them");
    }

    @Test
    void recognisesVirtualAdaptersByTheirName() {
        assertTrue(NetworkAdapters.looksVirtual("eth5", "Hyper-V Virtual Ethernet Adapter"));
        assertTrue(NetworkAdapters.looksVirtual("eth6", "VirtualBox Host-Only Ethernet Adapter"));
        assertTrue(NetworkAdapters.looksVirtual("eth7", "VMware Virtual Ethernet Adapter for VMnet8"));
        assertTrue(NetworkAdapters.looksVirtual("docker0", "docker0"));
        assertFalse(NetworkAdapters.looksVirtual("wlan1", "Intel(R) Wi-Fi 6E AX211 160MHz"));
        assertFalse(NetworkAdapters.looksVirtual("eth2", "Realtek PCIe GbE Family Controller"));
    }

    @Test
    void asksWindowsOftenOnlyWhileItMatters() {
        Set<String> addresses = Set.of("192.168.1.30");
        Map<String, NetworkAdapters.WindowsProfile> privateNet =
                Map.of("192.168.1.30", new NetworkAdapters.WindowsProfile("WLAN", false));
        Map<String, NetworkAdapters.WindowsProfile> publicNet =
                Map.of("192.168.1.30", new NetworkAdapters.WindowsProfile("WLAN", true));
        long seconds20 = TimeUnit.SECONDS.toNanos(20);
        long minutes6 = TimeUnit.MINUTES.toNanos(6);

        assertTrue(NetworkAdapters.profileQueryDue(false, Set.of(), addresses, Map.of(), 0),
                "no answer yet: ask");
        assertTrue(NetworkAdapters.profileQueryDue(true, Set.of("10.0.0.5"), addresses, privateNet, 0),
                "a changed adapter address: ask at once");
        assertTrue(NetworkAdapters.profileQueryDue(true, addresses, addresses, publicNet, seconds20),
                "a public network: ask again soon, so the hint goes once it is switched");
        assertFalse(NetworkAdapters.profileQueryDue(true, addresses, addresses, privateNet, seconds20),
                "a private network: no PowerShell every 15 seconds all day long");
        assertTrue(NetworkAdapters.profileQueryDue(true, addresses, addresses, privateNet, minutes6),
                "but still now and then");
    }
}
