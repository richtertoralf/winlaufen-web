package de.winlaufen.web.bridge.control;

import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * The IPv4 addresses of this computer's network adapters, for the result addresses (#126).
 *
 * <p>Everything here is a fixed call to the operating system; no value from the browser goes into
 * it. Bridge Control asks every second, so the adapters are read at most every few seconds. On
 * Windows the network profile of each address is read in the background as well: the firewall
 * rules of Sprecher-Web apply only to the profiles "Privat" and "Domäne".
 */
final class NetworkAdapters {

    /** One IPv4 address of an active adapter. {@code physical}: not recognisably virtual. */
    record Adapter(String name, String label, boolean physical, String address) { }

    /** The Windows network profile of one address, with the adapter name Windows shows. */
    record WindowsProfile(String alias, boolean isPublic) { }

    private static final long ADAPTER_TTL_NANOS = TimeUnit.SECONDS.toNanos(5);
    /** Often only while it matters: an address in a network with the profile "Öffentlich". */
    private static final long PROFILE_PUBLIC_NANOS = TimeUnit.SECONDS.toNanos(15);
    /** Otherwise rarely; a changed adapter address asks again at once. */
    private static final long PROFILE_CALM_NANOS = TimeUnit.MINUTES.toNanos(5);
    private static final long PROFILE_TIMEOUT_SECONDS = 10;

    /** Adapters that exist only inside this computer or for virtual machines and containers. */
    private static final Pattern VIRTUAL = Pattern.compile(
            "virtual|hyper-v|vmware|virtualbox|vbox|docker|wsl|pseudo|loopback|wireguard|tap-windows",
            Pattern.CASE_INSENSITIVE);

    /**
     * One line per IPv4 address of a connected network: address, profile and adapter name,
     * separated by tabs. Output in UTF-8, so an adapter name with umlauts arrives intact.
     *
     * <p>Without double quotes: under Windows {@link ProcessBuilder} wraps the argument in quotes
     * but does not escape inner ones, so PowerShell would lose them and stop with a syntax error.
     */
    static final String PROFILE_SCRIPT = "[Console]::OutputEncoding = [Text.Encoding]::UTF8; "
            + "Get-NetConnectionProfile | ForEach-Object { $p = $_; "
            + "Get-NetIPAddress -InterfaceIndex $p.InterfaceIndex -AddressFamily IPv4 "
            + "-ErrorAction SilentlyContinue | ForEach-Object { "
            + "($_.IPAddress, $p.NetworkCategory, $p.InterfaceAlias) -join [char]9 } }";

    private final boolean windows;
    private volatile List<Adapter> adapters = List.of();
    private volatile long adaptersReadAt;
    private volatile boolean adaptersRead;
    private volatile Map<String, WindowsProfile> profiles = Map.of();
    private volatile long profilesReadAt;
    private volatile boolean profilesRead;
    private volatile Set<String> profileAddresses = Set.of();
    private final AtomicBoolean profileQueryRunning = new AtomicBoolean();

    NetworkAdapters() {
        this(HostPlatform.WINDOWS.equals(HostPlatform.current()));
    }

    NetworkAdapters(boolean windows) {
        this.windows = windows;
    }

    /** The current adapters, read again when the last reading is older than a few seconds. */
    List<Adapter> adapters() {
        long now = System.nanoTime();
        if (!adaptersRead || now - adaptersReadAt > ADAPTER_TTL_NANOS) {
            adapters = read(profiles());
            adaptersReadAt = now;
            adaptersRead = true;
        }
        return adapters;
    }

    /**
     * Windows network profiles by IPv4 address; empty elsewhere and until the first query answered.
     * A query starts PowerShell and takes a moment, so it runs in the background and the last
     * answer is used meanwhile. It runs again when an adapter address changed, every 15 seconds
     * while an address is in a public network (so the hint goes once the operator switched), and
     * otherwise every 5 minutes: on the WinLaufen PC Bridge Control may stay open all day.
     */
    Map<String, WindowsProfile> profiles() {
        if (!windows) {
            return Map.of();
        }
        Set<String> addresses = Set.copyOf(adapters.stream().map(Adapter::address).toList());
        if (profileQueryDue(profilesRead, profileAddresses, addresses, profiles,
                System.nanoTime() - profilesReadAt)
                && profileQueryRunning.compareAndSet(false, true)) {
            Thread.ofVirtual().name("network-profiles").start(() -> {
                try {
                    profiles = queryWindowsProfiles();
                } finally {
                    profileAddresses = addresses;
                    profilesReadAt = System.nanoTime();
                    profilesRead = true;
                    profileQueryRunning.set(false);
                }
            });
        }
        return profiles;
    }

    static boolean profileQueryDue(boolean read, Set<String> askedFor, Set<String> addresses,
                                   Map<String, WindowsProfile> answer, long ageNanos) {
        if (!read || !askedFor.equals(addresses)) {
            return true;
        }
        boolean anyPublic = addresses.stream()
                .map(answer::get)
                .anyMatch(profile -> profile != null && profile.isPublic());
        return ageNanos > (anyPublic ? PROFILE_PUBLIC_NANOS : PROFILE_CALM_NANOS);
    }

    private static List<Adapter> read(Map<String, WindowsProfile> profiles) {
        List<Adapter> result = new ArrayList<>();
        try {
            for (NetworkInterface adapter : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!adapter.isUp() || adapter.isLoopback() || adapter.isVirtual()) {
                    continue;
                }
                String display = adapter.getDisplayName() == null ? adapter.getName() : adapter.getDisplayName();
                boolean physical = isPhysical(adapter.getName(), display);
                for (InetAddress address : Collections.list(adapter.getInetAddresses())) {
                    if (!(address instanceof Inet4Address) || address.isLoopbackAddress()
                            || address.isLinkLocalAddress() || address.isAnyLocalAddress()) {
                        continue;
                    }
                    String ip = address.getHostAddress();
                    WindowsProfile profile = profiles.get(ip);
                    String label = profile != null && !profile.alias().isBlank() ? profile.alias()
                            : isLinux() ? adapter.getName() : display;
                    result.add(new Adapter(adapter.getName(), label, physical, ip));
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

    private static Map<String, WindowsProfile> queryWindowsProfiles() {
        String systemRoot = System.getenv().getOrDefault("SystemRoot", "C:\\Windows");
        Path powershell = Path.of(systemRoot, "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
        Process process = null;
        try {
            process = new ProcessBuilder(powershell.toString(), "-NoProfile", "-NonInteractive",
                    "-ExecutionPolicy", "Bypass", "-Command", PROFILE_SCRIPT)
                    .redirectErrorStream(false)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            process.getOutputStream().close();
            // A few short lines fit into the pipe, so waiting first cannot block the query; a
            // query that hangs ends at the timeout instead of holding a thread forever.
            if (!process.waitFor(PROFILE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                return Map.of();
            }
            try (InputStream in = process.getInputStream()) {
                return parseWindowsProfiles(new String(in.readNBytes(64 * 1024), StandardCharsets.UTF_8));
            }
        } catch (IOException ex) {
            return Map.of();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return Map.of();
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }

    /** Reads the lines of {@link #PROFILE_SCRIPT}; anything else is ignored. */
    static Map<String, WindowsProfile> parseWindowsProfiles(String output) {
        Map<String, WindowsProfile> result = new HashMap<>();
        // Windows PowerShell may start UTF-8 output with a byte order mark.
        for (String line : output.replace("\uFEFF", "").split("\\R")) {
            String[] parts = line.strip().split("\t", 3);
            if (parts.length != 3 || !parts[0].matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
                continue;
            }
            boolean isPublic = parts[1].strip().toLowerCase(Locale.ROOT).equals("public");
            result.put(parts[0], new WindowsProfile(parts[2].strip(), isPublic));
        }
        return Map.copyOf(result);
    }
}
