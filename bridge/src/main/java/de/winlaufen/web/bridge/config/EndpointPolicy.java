package de.winlaufen.web.bridge.config;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;

/**
 * Transport rule for output endpoints.
 *
 * <p>Whether a live server stands in the LAN or on the Internet is the operator's decision, and
 * Sprecher-Web treats both alike (decision of 29.11.2026, #14). The operator therefore chooses
 * {@code ws} or {@code wss} with the address; nothing is blocked by the kind of address.
 * {@code wss} is always verified by the regular certificate and host-name check of the client
 * library, without any fallback to {@code ws}.
 *
 * <p>Plaintext is never silent: every {@code ws} endpoint that leaves this computer carries a
 * permanent {@link #transportWarning(OutputTargetType, URI) warning}, because the bridge's key
 * travels with it and whoever reads along can write. {@code RICHTER_PROJECTS} is a hosted Internet
 * product and always requires {@code wss}.
 */
public final class EndpointPolicy {

    /** Shown for every accepted plaintext endpoint that leaves this computer. */
    public static final String PLAINTEXT_WARNING =
            "Unverschlüsselte Verbindung (ws://). Wer die Verbindung mitliest, kann den "
                    + "Verbindungsschlüssel übernehmen und Daten einspeisen. Verschlüsselt: wss://";

    private EndpointPolicy() { }

    public static void validate(OutputTargetType type, URI endpoint) {
        if (endpoint == null || endpoint.getHost() == null) {
            throw new IllegalArgumentException("Ungültiger Target-Endpoint");
        }
        String scheme = scheme(endpoint);
        if (!"ws".equals(scheme) && !"wss".equals(scheme)) {
            throw new IllegalArgumentException("Ungültiger Target-Endpoint");
        }
        if (isWildcardOrMulticast(endpoint.getHost())) {
            throw new IllegalArgumentException("Diese Adresse bezeichnet keinen Live Server");
        }
        if (type == OutputTargetType.RICHTER_PROJECTS && !"wss".equals(scheme)) {
            throw new IllegalArgumentException("RICHTER_PROJECTS erfordert WSS");
        }
    }

    /**
     * The permanent warning for an already valid endpoint, or {@code null} when none is needed.
     *
     * <p>This is the single source of truth for the transport warning: Bridge Control renders exactly
     * this text and never derives a second security rule in JavaScript.
     */
    public static String transportWarning(OutputTargetType type, URI endpoint) {
        if (endpoint == null || endpoint.getHost() == null || !"ws".equals(scheme(endpoint))) {
            return null;
        }
        return isLoopback(endpoint.getHost()) ? null : PLAINTEXT_WARNING;
    }

    private static String scheme(URI endpoint) {
        return endpoint.getScheme() == null ? "" : endpoint.getScheme().toLowerCase(Locale.ROOT);
    }

    /** Only this computer: nothing that travels over a network. Purely syntactic, no DNS. */
    static boolean isLoopback(String host) {
        String value = stripBrackets(host).toLowerCase(Locale.ROOT);
        if ("localhost".equals(value)) {
            return true;
        }
        if (!isAddressLiteral(value)) {
            return false;
        }
        try {
            return InetAddress.getByName(value).isLoopbackAddress();
        } catch (UnknownHostException ex) {
            return false;
        }
    }

    /** {@code 0.0.0.0}, {@code ::} and multicast addresses are no target. Names are never resolved. */
    static boolean isWildcardOrMulticast(String host) {
        String value = stripBrackets(host).toLowerCase(Locale.ROOT);
        if (value.isEmpty() || !isAddressLiteral(value)) {
            return false;
        }
        try {
            InetAddress address = InetAddress.getByName(value);
            return address.isAnyLocalAddress() || address.isMulticastAddress();
        } catch (UnknownHostException ex) {
            return false;
        }
    }

    /** Accepts only literal IPv4/IPv6 forms, so {@code getByName} can never trigger a DNS lookup. */
    private static boolean isAddressLiteral(String value) {
        boolean digitsAndDots = value.matches("[0-9.]+");
        boolean ipv6 = value.indexOf(':') >= 0 && value.matches("[0-9a-f:.%]+");
        return digitsAndDots || ipv6;
    }

    private static String stripBrackets(String host) {
        if (host.startsWith("[") && host.endsWith("]") && host.length() > 2) {
            return host.substring(1, host.length() - 1);
        }
        return host;
    }
}
