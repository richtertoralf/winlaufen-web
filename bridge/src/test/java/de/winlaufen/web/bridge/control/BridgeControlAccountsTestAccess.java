package de.winlaufen.web.bridge.control;

/** Lets tests in other packages build a Basic header the same way. */
public final class BridgeControlAccountsTestAccess {
    private BridgeControlAccountsTestAccess() { }

    public static String basic(String user, String password) {
        return BridgeControlAccountsTest.basic(user, password);
    }
}
