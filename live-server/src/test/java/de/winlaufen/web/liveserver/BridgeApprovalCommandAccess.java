package de.winlaufen.web.liveserver;

import de.winlaufen.web.liveserver.config.LiveServerConfig;

import java.io.PrintStream;

/** Lets tests in other packages call the package-private command. */
public final class BridgeApprovalCommandAccess {
    private BridgeApprovalCommandAccess() { }

    public static int run(String[] args, LiveServerConfig config, PrintStream out, PrintStream err) {
        return BridgeApprovalCommand.run(args, config, out, err);
    }
}
