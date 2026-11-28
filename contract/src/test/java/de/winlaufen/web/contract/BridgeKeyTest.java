package de.winlaufen.web.contract;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BridgeKeyTest {

    @Test
    void generatedKeysAreRandomAndFitTheTargetSecretRules() {
        String one = BridgeKey.generate();
        String two = BridgeKey.generate();
        assertNotEquals(one, two);
        assertEquals(43, one.length(), "256 bits, base64url without padding");
        assertTrue(one.matches("[A-Za-z0-9_-]+"), "safe in a header and in a properties file");
    }

    @Test
    void theHashIsSha256AndTheIdItsFirstEightHexDigits() {
        String hash = BridgeKey.hash("local-development-secret");
        assertEquals(64, hash.length());
        assertTrue(BridgeKey.isHash(hash));
        assertEquals(hash.substring(0, 4).toUpperCase() + "-" + hash.substring(4, 8).toUpperCase(),
                BridgeKey.id("local-development-secret"));
    }

    @Test
    void anOperatorMayTypeTheIdInAnyCaseWithOrWithoutDash() {
        assertEquals("3F9A-21C0", BridgeKey.normalizeId("3f9a21c0"));
        assertEquals("3F9A-21C0", BridgeKey.normalizeId(" 3F9A-21c0 "));
        assertThrows(IllegalArgumentException.class, () -> BridgeKey.normalizeId("3F9A"));
        assertThrows(IllegalArgumentException.class, () -> BridgeKey.normalizeId("3F9A-21CG"));
    }
}
