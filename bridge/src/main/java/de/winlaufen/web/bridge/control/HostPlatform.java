package de.winlaufen.web.bridge.control;

import java.util.Locale;

/**
 * The platform this bridge runs on, for hints that name the operator's commands (#87, #13).
 * Linux has {@code sudo winlaufen-web …}; Windows has the Start menu entries and
 * {@code winlaufen-web …} of the setup. Nothing else depends on it.
 */
public final class HostPlatform {

    public static final String WINDOWS = "windows";
    public static final String LINUX = "linux";
    public static final String OTHER = "other";

    private HostPlatform() { }

    public static String current() {
        return of(System.getProperty("os.name", ""));
    }

    static String of(String osName) {
        String name = osName.toLowerCase(Locale.ROOT);
        if (name.startsWith("windows")) {
            return WINDOWS;
        }
        return name.startsWith("linux") ? LINUX : OTHER;
    }
}
