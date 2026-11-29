package de.winlaufen.web.liveserver;

import de.winlaufen.web.contract.BridgeApprovals;
import de.winlaufen.web.liveserver.config.LiveServerConfig;

import java.io.IOException;
import java.io.PrintStream;
import java.util.function.Supplier;

/**
 * {@code --check} of the live server (#12): resolves the configuration exactly as the service does
 * at start and reads the approval list. Changes nothing, prints no secret.
 *
 * <p>Return codes: 0 valid, 1 technical error, 2 invalid configuration.
 */
final class LiveConfigCheck {

    private LiveConfigCheck() { }

    static int run(Supplier<LiveServerConfig> configuration, PrintStream out) {
        LiveServerConfig config;
        try {
            config = configuration.get();
        } catch (RuntimeException invalid) {
            out.println("FEHLER: Live-Server-Konfiguration: " + invalid.getMessage());
            return 2;
        }
        out.println("OK: Live Server · HTTP " + config.httpBindAddress() + ":" + config.httpPort()
                + " · WebSocket " + config.webSocketBindAddress() + ":" + config.webSocketPort()
                + " · Channel " + config.channelId());
        if (config.namesFormerDefaultSecret()) {
            out.println("  HINWEIS: Die Konfiguration nennt den früheren Standardschlüssel; er wird nicht angenommen.");
        } else if (config.ingestSecret() != null) {
            out.println("  HINWEIS: Ein eigener fester Schlüssel ist gesetzt; Bridges mit diesem Schlüssel brauchen "
                    + "keine Freigabe.");
        }
        if (config.approvalsFile() == null) {
            out.println("  HINWEIS: Keine Freigabedatei konfiguriert (winlaufen.live.approvals).");
            return 0;
        }
        try {
            int approved = BridgeApprovals.read(config.approvalsFile()).size();
            out.println("OK: " + config.approvalsFile() + " · " + approved + " freigegebene Bridge(s)");
            return 0;
        } catch (IOException unreadable) {
            out.println("FEHLER: " + config.approvalsFile() + " nicht lesbar: " + unreadable.getMessage());
            return 1;
        }
    }
}
