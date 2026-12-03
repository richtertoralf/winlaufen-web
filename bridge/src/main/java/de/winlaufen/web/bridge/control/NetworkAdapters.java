package de.winlaufen.web.bridge.control;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * The IPv4 addresses of this computer's network adapters, for the result addresses (#126).
 *
 * <p>Everything here is a fixed call to the operating system; no value from the browser goes into
 * it. Bridge Control asks every second, so the adapters are read at most every few seconds.
 */
final class NetworkAdapters {

    /** One IPv4 address of an active adapter. {@code physical}: not recognisably virtual. */
    record Adapter(String name, String label, boolean physical, String address) { }

    private static final long ADAPTER_TTL_NANOS = TimeUnit.SECONDS.toNanos(5);

    /** Adapters that exist only inside this computer or for virtual machines and containers. */
    private static final Pattern VIRTUAL = Pattern.compile(
            "virtual|hyper-v|vmware|virtualbox|vbox|docker|wsl|pseudo|loopback|wireguard|tap-windows",
            Pattern.CASE_INSENSITIVE);

    private volatile List<Adapter> adapters = List.of();
    private volatile long adaptersReadAt;
    private volatile boolean adaptersRead;

    /** The current adapters, read again when the last reading is older than a few seconds. */
    List<Adapter> adapters() {
        long now = System.nanoTime();
        if (!adaptersRead || now - adaptersReadAt > ADAPTER_TTL_NANOS) {
            adapters = read();
            adaptersReadAt = now;
            adaptersRead = true;
        }
        return adapters;
    }

    private static List<Adapter> read() {
        List<Adapter> result = new ArrayList<>();
        try {
            for (NetworkInterface adapter : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!adapter.isUp() || adapter.isLoopback() || adapter.isVirtual()) {
                    continue;
                }
                String display = adapter.getDisplayName() == null ? adapter.getName() : adapter.getDisplayName();
                boolean physical = isPhysical(adapter.getName(), display);
                String label = isLinux() ? adapter.getName() : display;
                for (InetAddress address : Collections.list(adapter.getInetAddresses())) {
                    if (!(address instanceof Inet4Address) || address.isLoopbackAddress()
                            || address.isLinkLocalAddress() || address.isAnyLocalAddress()) {
                        continue;
                    }
                    result.add(new Adapter(adapter.getName(), label, physical, address.getHostAddress()));
                }
            }
        } catch (SocketException | RuntimeException ex) {
            // Without a readable adapter list only "Auf diesem Computer" remains; that is honest.
        }
        return List.copyOf(result);
    }

    /**
     * Under Linux a real adapter has a device behind it, exactly as {@code winlaufen-web --status}
     * decides; bridges, containers, tunnels and WireGuard have none. Elsewhere the name tells.
     */
    static boolean isPhysical(String name, String displayName) {
        if (isLinux()) {
            return Files.exists(Path.of("/sys/class/net", name, "device"));
        }
        return !looksVirtual(name, displayName);
    }

    static boolean looksVirtual(String name, String displayName) {
        return VIRTUAL.matcher(name).find() || VIRTUAL.matcher(displayName).find();
    }

    private static boolean isLinux() {
        return HostPlatform.LINUX.equals(HostPlatform.current());
    }
}
