package de.winlaufen.web.bridge.control;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #126: what the bridge reads from the operating system for the result addresses. */
class NetworkAdaptersTest {

    @Test
    void recognisesVirtualAdaptersByTheirName() {
        assertTrue(NetworkAdapters.looksVirtual("eth5", "Hyper-V Virtual Ethernet Adapter"));
        assertTrue(NetworkAdapters.looksVirtual("eth6", "VirtualBox Host-Only Ethernet Adapter"));
        assertTrue(NetworkAdapters.looksVirtual("eth7", "VMware Virtual Ethernet Adapter for VMnet8"));
        assertTrue(NetworkAdapters.looksVirtual("docker0", "docker0"));
        assertFalse(NetworkAdapters.looksVirtual("wlan1", "Intel(R) Wi-Fi 6E AX211 160MHz"));
        assertFalse(NetworkAdapters.looksVirtual("eth2", "Realtek PCIe GbE Family Controller"));
    }
}
