package de.winlaufen.web.liveserver;

import de.winlaufen.web.contract.BridgeApprovals;
import de.winlaufen.web.contract.BridgeKey;
import de.winlaufen.web.liveserver.config.LiveServerConfig;
import de.winlaufen.web.liveserver.web.BridgeAuthorization;

import java.io.PrintStream;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The operator side of the bridge approval (#14): {@code --list}, {@code --approve <id>},
 * {@code --revoke <id>}. {@code winlaufen-web} calls it with the paths of the installation.
 *
 * <p>Return codes as for every administration command: 0 done, 1 not changed or technical error,
 * 2 invalid parameters.
 */
final class BridgeApprovalCommand {

    private BridgeApprovalCommand() { }

    /**
     * How the operator approves a bridge at this live server (#87), for the platform it runs on:
     * Linux has the administration command, Windows calls the live server itself.
     */
    static String howToApprove() {
        return howToApprove(System.getProperty("os.name", ""));
    }

    static String howToApprove(String osName) {
        return osName.startsWith("Windows")
                ? "in einer PowerShell als Administrator den Live Server mit --approve aufrufen, siehe "
                        + "INSTALLATION.md, Abschnitt „Bridge am Live Server freigeben“"
                : "winlaufen-web --approve";
    }

    static int run(String[] args, LiveServerConfig config, PrintStream out, PrintStream err) {
        try {
            if (args.length == 1 && "--list".equals(args[0])) {
                return list(config, out, err);
            }
            if (args.length == 2 && "--approve".equals(args[0])) {
                return approve(config, BridgeKey.normalizeId(args[1]), out, err);
            }
            if (args.length == 2 && "--revoke".equals(args[0])) {
                return revoke(config, BridgeKey.normalizeId(args[1]), out, err);
            }
            err.println("Verwendung: --list | --approve KENNUNG | --revoke KENNUNG");
            return 2;
        } catch (IllegalArgumentException invalid) {
            err.println(invalid.getMessage());
            return 2;
        } catch (Exception failure) {
            err.println("Fehler: " + failure.getMessage());
            return 1;
        }
    }

    private static int list(LiveServerConfig config, PrintStream out, PrintStream err) throws Exception {
        if (!configured(config, err)) {
            return 1;
        }
        List<BridgeApprovals.Approval> approved = BridgeApprovals.read(config.approvalsFile());
        Set<String> approvedHashes = approved.stream().map(BridgeApprovals.Approval::hash)
                .collect(Collectors.toSet());
        List<BridgeAuthorization.Pending> pending = BridgeAuthorization.readPending(config.pendingFile()).stream()
                .filter(entry -> !approvedHashes.contains(entry.hash())).toList();
        out.println("Freigegebene Bridges: " + approved.size());
        approved.forEach(entry -> out.println("  " + entry.id() + label(entry.name())));
        out.println("Wartende Bridges: " + pending.size());
        pending.forEach(entry -> out.println("  " + entry.id() + label(entry.name())
                + " · zuletzt " + entry.lastSeen()));
        return 0;
    }

    private static int approve(LiveServerConfig config, String id, PrintStream out, PrintStream err)
            throws Exception {
        if (!configured(config, err)) {
            return 1;
        }
        boolean already = BridgeApprovals.read(config.approvalsFile()).stream()
                .anyMatch(entry -> entry.id().equals(id));
        if (already) {
            out.println("Bridge " + id + " ist bereits freigegeben.");
            return 1;
        }
        Optional<BridgeAuthorization.Pending> request = BridgeAuthorization.readPending(config.pendingFile())
                .stream().filter(entry -> entry.id().equals(id)).findFirst();
        if (request.isEmpty()) {
            err.println("Keine wartende Bridge mit Kennung " + id + ". Die Bridge muss sich zuerst "
                    + "verbinden; wartende Bridges zeigt winlaufen-web --status.");
            return 1;
        }
        BridgeApprovals.add(config.approvalsFile(),
                new BridgeApprovals.Approval(request.get().hash(), null, request.get().name()));
        out.println("Bridge " + id + label(request.get().name()) + " freigegeben. Sie verbindet sich "
                + "beim nächsten Versuch, nach höchstens etwa zehn Sekunden.");
        return 0;
    }

    private static int revoke(LiveServerConfig config, String id, PrintStream out, PrintStream err)
            throws Exception {
        if (!configured(config, err)) {
            return 1;
        }
        Optional<BridgeApprovals.Approval> removed = BridgeApprovals.remove(config.approvalsFile(), id);
        if (removed.isEmpty()) {
            err.println("Keine freigegebene Bridge mit Kennung " + id + ".");
            return 1;
        }
        out.println("Freigabe für Bridge " + id + label(removed.get().name()) + " entzogen. Eine "
                + "bestehende Verbindung endet innerhalb weniger Sekunden.");
        return 0;
    }

    private static boolean configured(LiveServerConfig config, PrintStream err) {
        if (config.approvalsFile() == null || config.pendingFile() == null) {
            err.println("Freigabedateien nicht konfiguriert (winlaufen.live.approvals, winlaufen.live.pending).");
            return false;
        }
        return true;
    }

    private static String label(String name) {
        return name == null || name.isEmpty() ? "" : " (" + name + ")";
    }
}
