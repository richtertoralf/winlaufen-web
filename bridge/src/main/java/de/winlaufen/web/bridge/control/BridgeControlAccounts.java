package de.winlaufen.web.bridge.control;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Pattern;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Local accounts of Bridge Control (#56), after the product family standard "Lokale
 * Benutzerkonten" (ADR-005, points 1 and 6).
 *
 * <p>One file next to {@code bridge.properties}, managed by the application: one line
 * {@code benutzer:pbkdf2-sha256$600000$<salt-hex>$<hash-hex>} per account. PBKDF2-HMAC-SHA-256 comes
 * with the Java runtime; the iteration count is part of the stored value, so it can be raised later
 * without breaking existing hashes. The service never creates an account; the installer does, and
 * {@code winlaufen-web --reset-admin-password} sets a password.
 */
public final class BridgeControlAccounts {

    public static final String FILE_NAME = "bridge-control-users";
    public static final String ADMIN = "admin";
    static final int ITERATIONS = 600_000;
    private static final int SALT_BYTES = 16;
    private static final int HASH_BYTES = 32;
    private static final Pattern USER = Pattern.compile("[A-Za-z0-9._-]{1,64}");
    private static final Pattern STORED = Pattern.compile("pbkdf2-sha256\\$(\\d{1,9})\\$([0-9a-f]+)\\$([0-9a-f]{64})");
    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * What the operator does while Bridge Control is locked (#87), for the platform this bridge runs
     * on: Linux has the administration command, Windows calls the bridge itself.
     */
    public static String remedy() {
        return remedy(HostPlatform.current());
    }

    static String remedy(String platform) {
        return HostPlatform.WINDOWS.equals(platform)
                ? "Abhilfe: Startmenü „WinLaufen Web – Passwort ändern“ oder winlaufen-web --reset-admin-password "
                        + "als Administrator (INSTALLATION.md, Abschnitt „Bridge Control: Anmeldung“)"
                : "Abhilfe: sudo winlaufen-web --reset-admin-password";
    }

    /** Lengths for new passwords only; the defaults of the standard are 5 to 1024 characters. */
    public record PasswordRules(int min, int max) {
        public static final PasswordRules DEFAULT = new PasswordRules(5, 1024);

        /** Invalid values never stop anything: the defaults apply, and the caller names the problem. */
        public static PasswordRules of(String min, String max, List<String> problems) {
            if (min == null && max == null) {
                return DEFAULT;
            }
            try {
                int low = min == null ? DEFAULT.min : Integer.parseInt(min.trim());
                int high = max == null ? DEFAULT.max : Integer.parseInt(max.trim());
                if (low >= 1 && low <= high && high <= 1024) {
                    return new PasswordRules(low, high);
                }
            } catch (NumberFormatException invalid) {
                // reported below
            }
            problems.add("Ungültige Längengrenzen (auth.password_min_length/auth.password_max_length). "
                    + "Verwendet werden " + DEFAULT.min + " bis " + DEFAULT.max + ".");
            return DEFAULT;
        }

        /**
         * The limits from {@code bridge.properties} ({@code auth.password_min_length},
         * {@code auth.password_max_length}); shared by {@code --reset-admin-password} and the
         * password change in the browser (#98). An unreadable file leaves the defaults.
         */
        public static PasswordRules fromConfig(Path bridgeConfig, List<String> problems) {
            Properties values = new Properties();
            if (Files.isReadable(bridgeConfig)) {
                try (InputStream input = Files.newInputStream(bridgeConfig)) {
                    values.load(input);
                } catch (IOException unreadable) {
                    problems.add("Konfiguration nicht lesbar (" + bridgeConfig + "); es gelten die Standardgrenzen.");
                }
            }
            return of(values.getProperty("auth.password_min_length"),
                    values.getProperty("auth.password_max_length"), problems);
        }

        /** The message for a password outside the limits, or {@code null}. */
        public String violation(String password) {
            int length = password.codePointCount(0, password.length());
            return length < min || length > max
                    ? "Das Passwort muss " + min + " bis " + max + " Zeichen lang sein." : null;
        }
    }

    /** What the file holds: the valid accounts and, per line number, what could not be used. */
    public record Contents(Map<String, String> accounts, List<String> problems, boolean present) { }

    private final Path file;
    private FileTime version;
    private Map<String, String> accounts = Map.of();
    /** User and a hash of a password that already passed the expensive check, until the file changes. */
    private final Map<String, String> verified = new LinkedHashMap<>();

    public BridgeControlAccounts(Path file) {
        this.file = file;
    }

    public static Path nextTo(Path bridgeConfig) {
        return bridgeConfig.toAbsolutePath().resolveSibling(FILE_NAME);
    }

    public Path file() {
        return file;
    }

    /** Result of an authorization header. */
    public enum Check { ACCEPTED, REJECTED, LOCKED }

    /**
     * Fail closed for the signed-in area only: without a usable file nobody may write, and the
     * caller answers "locked" with the reset command. Everything else keeps running.
     */
    public synchronized Check check(String authorization) {
        reload();
        if (accounts.isEmpty()) {
            return Check.LOCKED;
        }
        String[] credentials = basic(authorization);
        if (credentials == null) {
            return Check.REJECTED;
        }
        String stored = accounts.get(credentials[0]);
        if (stored == null) {
            return Check.REJECTED;
        }
        String memo = sha256(credentials[0] + "\u0000" + credentials[1] + "\u0000" + stored);
        if (memo.equals(verified.get(credentials[0]))) {
            return Check.ACCEPTED;
        }
        if (!verify(stored, credentials[1])) {
            return Check.REJECTED;
        }
        verified.put(credentials[0], memo);
        return Check.ACCEPTED;
    }

    /** The user an authorization header names, or {@code null}; it says nothing about the password. */
    public static String user(String authorization) {
        String[] credentials = basic(authorization);
        return credentials == null ? null : credentials[0];
    }

    /** Whether {@code password} is the current password of {@code user} (#98). */
    public synchronized boolean matches(String user, String password) {
        reload();
        String stored = user == null ? null : accounts.get(user);
        return stored != null && password != null && verify(stored, password);
    }

    /**
     * Reads the file again on the next check. The file is normally noticed by its modification
     * time; after a change made in this process that must not depend on the clock resolution of
     * the file system (#98).
     */
    public synchronized void reloadNow() {
        version = null;
    }

    public synchronized boolean locked() {
        reload();
        return accounts.isEmpty();
    }

    private void reload() {
        try {
            FileTime current = Files.getLastModifiedTime(file);
            if (current.equals(version)) {
                return;
            }
            accounts = read(file).accounts();
            version = current;
        } catch (IOException | RuntimeException unreadable) {
            accounts = Map.of();
            version = null;
        }
        verified.clear();
    }

    public static Contents read(Path file) throws IOException {
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (NoSuchFileException missing) {
            return new Contents(Map.of(), List.of(), false);
        }
        Map<String, String> accounts = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index).strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            int colon = line.indexOf(':');
            String user = colon > 0 ? line.substring(0, colon) : "";
            String stored = colon > 0 ? line.substring(colon + 1) : "";
            if (!USER.matcher(user).matches() || !STORED.matcher(stored).matches()) {
                problems.add("Zeile " + (index + 1) + " ist kein gültiges Konto.");
                continue;
            }
            accounts.putIfAbsent(user, stored);
        }
        return new Contents(Map.copyOf(accounts), List.copyOf(problems), true);
    }

    /**
     * Sets the password of one account and keeps every other valid account. A defective file is
     * saved first as {@code <file>.defekt-<JJJJMMTT-hhmmss>}; nothing disappears silently.
     *
     * @return what the operator is told: the backup, entries not taken over, the short-password hint
     */
    public static List<String> setPassword(Path file, String user, String password, PasswordRules rules)
            throws IOException {
        if (!USER.matcher(user).matches()) {
            throw new IllegalArgumentException("Ungültiger Benutzername: erlaubt sind A–Z a–z 0–9 . _ -, 1 bis 64 Zeichen.");
        }
        String violation = rules.violation(password);
        if (violation != null) {
            throw new IllegalArgumentException(violation);
        }
        List<String> notes = new ArrayList<>();
        Contents contents;
        try {
            contents = read(file);
        } catch (IOException unreadable) {
            contents = new Contents(Map.of(), List.of("Datei nicht lesbar: " + unreadable.getMessage()), true);
        }
        if (!contents.problems().isEmpty()) {
            Path backup = file.resolveSibling(file.getFileName() + ".defekt-"
                    + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
            Files.copy(file, backup, StandardCopyOption.COPY_ATTRIBUTES);
            notes.add("Defekte Kontendatei gesichert: " + backup);
            contents.problems().forEach(problem -> notes.add("Nicht übernommen: " + problem));
        }
        Map<String, String> accounts = new LinkedHashMap<>(contents.accounts());
        accounts.put(user, hash(password));
        StringBuilder text = new StringBuilder("# Konten von Bridge Control. Verwaltet mit winlaufen-web"
                + " --reset-admin-password; je Zeile Benutzer und gesalzener Hash.\n");
        accounts.forEach((name, stored) -> text.append(name).append(':').append(stored).append('\n'));
        write(file, text.toString());
        if (password.codePointCount(0, password.length()) < 12) {
            notes.add("Hinweis: Kurze Passwörter sind im Netz leichter zu erraten.");
        }
        return notes;
    }

    /** At least 16 characters from the random source, within the default limits. */
    public static String randomPassword() {
        byte[] bytes = new byte[15];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String password) {
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        return "pbkdf2-sha256$" + ITERATIONS + "$" + HexFormat.of().formatHex(salt) + "$"
                + HexFormat.of().formatHex(pbkdf2(password, salt, ITERATIONS));
    }

    static boolean verify(String stored, String password) {
        var match = STORED.matcher(stored);
        if (!match.matches()) {
            return false;
        }
        byte[] expected = HexFormat.of().parseHex(match.group(3));
        byte[] actual = pbkdf2(password, HexFormat.of().parseHex(match.group(2)), Integer.parseInt(match.group(1)));
        return MessageDigest.isEqual(expected, actual);
    }

    private static byte[] pbkdf2(String password, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, HASH_BYTES * 8);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new IllegalStateException("PBKDF2 fehlt in der Laufzeitumgebung", e);
        } finally {
            spec.clearPassword();
        }
    }

    private static String[] basic(String authorization) {
        if (authorization == null || !authorization.regionMatches(true, 0, "Basic ", 0, 6)) {
            return null;
        }
        try {
            String decoded = new String(Base64.getDecoder().decode(authorization.substring(6).trim()),
                    StandardCharsets.UTF_8);
            int colon = decoded.indexOf(':');
            return colon < 0 ? null : new String[]{decoded.substring(0, colon), decoded.substring(colon + 1)};
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Atomically, with the rights of the existing file; a new file is readable by its owner only.
     * Bridge Control changes passwords itself (#98), so under the standard "Lokale Benutzerkonten"
     * the file belongs to the service account with {@code 0600}.
     */
    private static void write(Path file, String text) throws IOException {
        Path directory = file.toAbsolutePath().getParent();
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, ".accounts", ".tmp");
        try {
            PosixFileAttributeView view = Files.getFileAttributeView(temporary, PosixFileAttributeView.class);
            if (view != null) {
                if (Files.exists(file)) {
                    PosixFileAttributeView source = Files.getFileAttributeView(file, PosixFileAttributeView.class);
                    view.setPermissions(source.readAttributes().permissions());
                    try {
                        view.setGroup(source.readAttributes().group());
                        view.setOwner(source.getOwner());
                    } catch (IOException | UnsupportedOperationException notPermitted) {
                        // The rights never grant more than before.
                    }
                } else {
                    view.setPermissions(PosixFilePermissions.fromString("rw-------"));
                }
            }
            Files.writeString(temporary, text, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
