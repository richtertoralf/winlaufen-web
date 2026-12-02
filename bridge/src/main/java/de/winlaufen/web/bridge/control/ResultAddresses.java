package de.winlaufen.web.bridge.control;

import de.winlaufen.web.bridge.config.OutputTargetConfig;
import de.winlaufen.web.bridge.config.OutputTargetType;
import de.winlaufen.web.bridge.output.OutputConnectionState;
import de.winlaufen.web.bridge.output.OutputTargetRuntime;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The addresses at which speakers, coaches, athletes and spectators open the live results (#126).
 *
 * <p>Everyone uses the same address; Bridge Control shows it at the top, independent of how the
 * page itself was opened. In order: the addresses of this computer for other devices in the
 * network, the address of every further live server, and the address on this computer. An address
 * counts as usable only while the live server behind it is connected. The hints name what this
 * computer can recognise itself: no network, a live server that is not connected, and a Windows
 * network profile in which the firewall rules of Sprecher-Web do not apply.
 *
 * <p>Read only, no secret: the addresses of this computer are none (ADR-005).
 */
public final class ResultAddresses {

    /** Fixed ports of the product, see installer/common/dist-manifest.env. */
    static final int LIVE_HTTP_PORT = 44440;
    static final int LIVE_WEBSOCKET_PORT = 44441;

    public enum Scope { NETWORK, LIVE_SERVER, THIS_COMPUTER }

    private static final String NOT_CONNECTED = "Ergebnisanzeige nicht verbunden";
    private static final String PUBLIC_NETWORK = "Windows-Netzwerk „Öffentlich“: für andere Geräte gesperrt";

    /**
     * {@code adapter}: the adapter of a network address, otherwise {@code null}. {@code note}: why
     * the address does not work right now, in the operator's words, or {@code null}.
     */
    public record Address(Scope scope, String url, String adapter, boolean usable, String note) { }

    public record View(List<Address> addresses, List<String> hints) {
        public static final View NONE = new View(List.of(), List.of());

        /** Whether {@code url} is one of the addresses offered right now. */
        public boolean offers(String url) {
            return addresses.stream().anyMatch(address -> address.url().equals(url));
        }
    }

    private final Supplier<List<NetworkAdapters.Adapter>> adapters;
    private final Supplier<Map<String, NetworkAdapters.WindowsProfile>> profiles;

    public ResultAddresses() {
        this(new NetworkAdapters());
    }

    private ResultAddresses(NetworkAdapters adapters) {
        this(adapters::adapters, adapters::profiles);
    }

    /** For tests: fixed adapters and profiles instead of this computer's. */
    ResultAddresses(Supplier<List<NetworkAdapters.Adapter>> adapters,
                    Supplier<Map<String, NetworkAdapters.WindowsProfile>> profiles) {
        this.adapters = adapters;
        this.profiles = profiles;
    }

    public View view(List<OutputTargetConfig> targets, List<OutputTargetRuntime> runtimes) {
        return view(targets, runtimes, adapters.get(), profiles.get());
    }

    static View view(List<OutputTargetConfig> targets, List<OutputTargetRuntime> runtimes,
                     List<NetworkAdapters.Adapter> adapters,
                     Map<String, NetworkAdapters.WindowsProfile> profiles) {
        List<Address> network = new ArrayList<>();
        List<Address> liveServers = new ArrayList<>();
        Address thisComputer = null;
        List<String> hints = new ArrayList<>();

        OutputTargetConfig local = targets.stream()
                .filter(ResultAddresses::isLocalTarget)
                .findFirst().orElse(null);
        if (local != null && local.endpoint().getPort() == LIVE_WEBSOCKET_PORT) {
            boolean usable = connected(local, runtimes);
            String localNote = usable ? null : NOT_CONNECTED;
            List<NetworkAdapters.Adapter> forOthers = forOtherDevices(adapters);
            for (NetworkAdapters.Adapter adapter : forOthers) {
                NetworkAdapters.WindowsProfile profile = profiles.get(adapter.address());
                boolean blocked = profile != null && profile.isPublic();
                network.add(new Address(Scope.NETWORK, "http://" + adapter.address() + ":" + LIVE_HTTP_PORT + "/",
                        adapter.label(), usable && !blocked, blocked ? PUBLIC_NETWORK : localNote));
            }
            thisComputer = new Address(Scope.THIS_COMPUTER, "http://localhost:" + LIVE_HTTP_PORT + "/", null,
                    usable, localNote);
            if (!usable) {
                hints.add("Die Ergebnisanzeige auf diesem Computer ist gerade nicht verbunden.");
            }
            if (forOthers.isEmpty()) {
                hints.add("Keine Netzwerkverbindung: Die Ergebnisse sind nur auf diesem Computer sichtbar.");
            }
            Set<String> publicNetworks = new LinkedHashSet<>();
            for (NetworkAdapters.Adapter adapter : forOthers) {
                NetworkAdapters.WindowsProfile profile = profiles.get(adapter.address());
                if (profile != null && profile.isPublic()) {
                    publicNetworks.add(profile.alias().isBlank() ? adapter.label() : profile.alias());
                }
            }
            for (String name : publicNetworks) {
                hints.add("Windows stuft das Netzwerk „" + name + "“ als öffentlich ein. Dort lässt die "
                        + "Firewall andere Geräte nicht zu den Ergebnissen. Wenn Sie diesem Netzwerk "
                        + "vertrauen: Einstellungen → Netzwerk und Internet → „" + name + "“ → "
                        + "Netzwerkprofiltyp „Privates Netzwerk“ wählen (bei WLAN in den Eigenschaften "
                        + "des Netzwerks).");
            }
        } else if (local != null) {
            hints.add("Die Adresse der Ergebnisanzeige hängt von der Konfiguration des Live Servers ab.");
        }

        for (OutputTargetConfig target : targets) {
            if (target == local || !target.enabled()) {
                continue;
            }
            String url = viewerUrl(target.endpoint());
            if (url != null) {
                boolean usable = connected(target, runtimes);
                liveServers.add(new Address(Scope.LIVE_SERVER, url, null, usable,
                        usable ? null : "Live-Server nicht verbunden"));
            }
        }

        List<Address> addresses = new ArrayList<>(network);
        addresses.addAll(liveServers);
        if (thisComputer != null) {
            addresses.add(thisComputer);
        }
        return new View(List.copyOf(addresses), List.copyOf(hints));
    }

    /**
     * The adapters other devices can reach: IPv4, not loopback, not link-local. Real adapters
     * first; when there is none, every remaining address, as {@code winlaufen-web --status} does.
     */
    static List<NetworkAdapters.Adapter> forOtherDevices(List<NetworkAdapters.Adapter> adapters) {
        List<NetworkAdapters.Adapter> usable = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (NetworkAdapters.Adapter adapter : adapters) {
            if (reachableFromOthers(adapter.address()) && seen.add(adapter.address())) {
                usable.add(adapter);
            }
        }
        List<NetworkAdapters.Adapter> physical = usable.stream().filter(NetworkAdapters.Adapter::physical).toList();
        return physical.isEmpty() ? List.copyOf(usable) : physical;
    }

    static boolean reachableFromOthers(String ipv4) {
        if (ipv4 == null || !ipv4.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
            return false;
        }
        return !ipv4.startsWith("127.") && !ipv4.startsWith("169.254.") && !ipv4.equals("0.0.0.0");
    }

    /**
     * The web view behind an ingest endpoint. Encrypted ({@code wss}) means a reverse proxy with a
     * certificate, which serves the web view at the root of the same host. Unencrypted ({@code ws})
     * is known only on the agreed port block; any other port yields no invented address.
     */
    static String viewerUrl(URI endpoint) {
        if (endpoint == null || endpoint.getHost() == null) {
            return null;
        }
        String scheme = endpoint.getScheme() == null ? "" : endpoint.getScheme().toLowerCase(Locale.ROOT);
        if (scheme.equals("wss")) {
            return "https://" + endpoint.getHost() + (endpoint.getPort() == -1 ? "" : ":" + endpoint.getPort()) + "/";
        }
        if (scheme.equals("ws") && endpoint.getPort() == LIVE_WEBSOCKET_PORT) {
            return "http://" + endpoint.getHost() + ":" + LIVE_HTTP_PORT + "/";
        }
        return null;
    }

    /** The target the installer sets up for the live server on this computer. */
    static boolean isLocalTarget(OutputTargetConfig target) {
        if (target.type() != OutputTargetType.LOCAL || !target.enabled() || target.endpoint() == null) {
            return false;
        }
        String host = target.endpoint().getHost();
        if (host == null) {
            return false;
        }
        String value = host.toLowerCase(Locale.ROOT);
        return value.equals("localhost") || value.equals("[::1]") || value.equals("::1")
                || value.matches("127\\.\\d+\\.\\d+\\.\\d+");
    }

    private static boolean connected(OutputTargetConfig target, List<OutputTargetRuntime> runtimes) {
        return runtimes.stream().anyMatch(runtime -> runtime.targetId().equals(target.id())
                && runtime.state() == OutputConnectionState.CONNECTED);
    }
}
