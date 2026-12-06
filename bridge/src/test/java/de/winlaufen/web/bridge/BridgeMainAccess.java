package de.winlaufen.web.bridge;

import de.winlaufen.web.bridge.config.BridgeConfig;
import de.winlaufen.web.bridge.config.BridgeConfigStore;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

/** Test access to package-private steps of {@link BridgeMain}. */
public final class BridgeMainAccess {

    private BridgeMainAccess() {
    }

    public static void forgetOperatorEvent(BridgeConfigStore store, AtomicReference<BridgeConfig> config)
            throws IOException {
        BridgeMain.forgetOperatorEvent(store, config);
    }
}
