package de.winlaufen.web.contract;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The key a bridge presents to a live server, and the two values derived from it.
 *
 * <p>The bridge creates its key itself; nobody types, copies or transfers it. The live server
 * stores only the {@link #hash(String) hash} of a key it accepts, so a copy of its file yields no
 * usable key. The {@link #id(String) short id} is shown on both sides — in Bridge Control and in
 * {@code winlaufen-web --status} — so that the operator can see that a pending request really is
 * this bridge before approving it. It is derived from the hash and is no secret.
 */
public final class BridgeKey {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern HASH = Pattern.compile("[0-9a-f]{64}");
    private static final Pattern ID = Pattern.compile("[0-9A-F]{4}-[0-9A-F]{4}");

    private BridgeKey() { }

    /** 256 random bits, URL- and header-safe. */
    public static String generate() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** SHA-256 of the key, lower-case hex. */
    public static String hash(String key) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 fehlt in der Laufzeitumgebung", e);
        }
    }

    /** The short id of a key, for example {@code 3F9A-21C0}. */
    public static String id(String key) {
        return idOfHash(hash(key));
    }

    public static String idOfHash(String hash) {
        if (!isHash(hash)) {
            throw new IllegalArgumentException("Ungültiger Schlüssel-Hash");
        }
        String head = hash.substring(0, 8).toUpperCase(Locale.ROOT);
        return head.substring(0, 4) + "-" + head.substring(4);
    }

    public static boolean isHash(String value) {
        return value != null && HASH.matcher(value).matches();
    }

    /** Accepts what an operator types: any case, with or without the dash. */
    public static String normalizeId(String value) {
        String text = value == null ? "" : value.trim().toUpperCase(Locale.ROOT).replace("-", "");
        String id = text.length() == 8 ? text.substring(0, 4) + "-" + text.substring(4) : text;
        if (!ID.matcher(id).matches()) {
            throw new IllegalArgumentException("Ungültige Kennung: " + value + " (Form XXXX-XXXX)");
        }
        return id;
    }
}
