package de.winlaufen.web.bridge;

import de.winlaufen.web.bridge.config.BridgeConfig;
import de.winlaufen.web.bridge.config.BridgeConfigStore;
import de.winlaufen.web.bridge.startlist.CanonicalStartList;
import de.winlaufen.web.bridge.state.CanonicalStateStore;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** Test access to package-private steps of {@link BridgeMain}. */
public final class BridgeMainAccess {

    private BridgeMainAccess() {
    }

    public static void forgetOperatorEvent(BridgeConfigStore store, AtomicReference<BridgeConfig> config)
            throws IOException {
        BridgeMain.forgetOperatorEvent(store, config);
    }

    public static Consumer<CanonicalStartList> eventFollowsStartList(BridgeConfigStore store,
            AtomicReference<BridgeConfig> config, CanonicalStateStore state) {
        return BridgeMain.eventFollowsStartList(store, config, state);
    }
}
