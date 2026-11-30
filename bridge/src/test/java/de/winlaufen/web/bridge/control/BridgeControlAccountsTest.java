package de.winlaufen.web.bridge.control;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** #56, standard "Lokale Benutzerkonten", section 9. */
class BridgeControlAccountsTest {

    @TempDir Path dir;

    @Test
    void storesPbkdf2Sha256WithTheIterationsInTheValueAndVerifiesConstantTime() {
        String stored = BridgeControlAccounts.hash("geheim-genug");
        assertTrue(stored.matches("pbkdf2-sha256\\$600000\\$[0-9a-f]{32}\\$[0-9a-f]{64}"), stored);
        assertTrue(BridgeControlAccounts.verify(stored, "geheim-genug"));
        assertFalse(BridgeControlAccounts.verify(stored, "geheim-genuG"));
        assertFalse(BridgeControlAccounts.hash("geheim-genug").equals(stored), "a fresh salt every time");
    }

    @Test
    void lengthLimitsApplyToNewPasswordsOnlyAtTheirBoundaries() {
        var rules = new BridgeControlAccounts.PasswordRules(5, 8);
        assertTrue(rules.violation("1234") != null, "minimum - 1");
        assertNull(rules.violation("12345"), "minimum");
        assertNull(rules.violation("12345678"), "maximum");
        assertTrue(rules.violation("123456789") != null, "maximum + 1");
        assertNull(rules.violation("äöüß€"), "characters, not bytes, are counted");
    }

    @Test
    void invalidLimitsFallBackToTheDefaultsAndSaySo() {
        List<String> problems = new ArrayList<>();
        assertEquals(BridgeControlAccounts.PasswordRules.DEFAULT,
                BridgeControlAccounts.PasswordRules.of("20", "10", problems));
        assertTrue(problems.getFirst().contains("5 bis 1024"));
        assertEquals(BridgeControlAccounts.PasswordRules.DEFAULT,
                BridgeControlAccounts.PasswordRules.of(null, null, new ArrayList<>()));
        assertEquals(new BridgeControlAccounts.PasswordRules(8, 64),
                BridgeControlAccounts.PasswordRules.of("8", "64", new ArrayList<>()));
    }

    @Test
    void aMissingEmptyOrBrokenFileLocksWritingAndNeverOpensIt() throws Exception {
        Path file = dir.resolve(BridgeControlAccounts.FILE_NAME);
        var accounts = new BridgeControlAccounts(file);
        assertEquals(BridgeControlAccounts.Check.LOCKED, accounts.check(basic("admin", "x")));
        Files.writeString(file, "# leer\n");
        assertEquals(BridgeControlAccounts.Check.LOCKED, accounts.check(basic("admin", "x")));
        Files.writeString(file, "admin:klartext\n");
        touch(file, 1);
        assertEquals(BridgeControlAccounts.Check.LOCKED, accounts.check(basic("admin", "klartext")));
    }

    @Test
    void acceptsTheRightPasswordRejectsOthersAndForgetsTheMemoWhenTheFileChanges() throws Exception {
        Path file = dir.resolve(BridgeControlAccounts.FILE_NAME);
        BridgeControlAccounts.setPassword(file, "admin", "erstes-passwort",
                BridgeControlAccounts.PasswordRules.DEFAULT);
        var accounts = new BridgeControlAccounts(file);

        assertEquals(BridgeControlAccounts.Check.ACCEPTED, accounts.check(basic("admin", "erstes-passwort")));
        long start = System.nanoTime();
        assertEquals(BridgeControlAccounts.Check.ACCEPTED, accounts.check(basic("admin", "erstes-passwort")));
        assertTrue(System.nanoTime() - start < 50_000_000L, "a repeated check does not recompute PBKDF2");
        assertEquals(BridgeControlAccounts.Check.REJECTED, accounts.check(basic("admin", "falsch")));
        assertEquals(BridgeControlAccounts.Check.REJECTED, accounts.check(basic("fremd", "erstes-passwort")));
        assertEquals(BridgeControlAccounts.Check.REJECTED, accounts.check(null));
        assertEquals(BridgeControlAccounts.Check.REJECTED, accounts.check("Bearer x"));

        BridgeControlAccounts.setPassword(file, "admin", "zweites-passwort",
                BridgeControlAccounts.PasswordRules.DEFAULT);
        touch(file, 2);
        assertEquals(BridgeControlAccounts.Check.REJECTED, accounts.check(basic("admin", "erstes-passwort")));
        assertEquals(BridgeControlAccounts.Check.ACCEPTED, accounts.check(basic("admin", "zweites-passwort")));
    }

    @Test
    void resettingSavesADefectiveFileKeepsValidAccountsAndNamesTheRest() throws Exception {
        Path file = dir.resolve(BridgeControlAccounts.FILE_NAME);
        String kept = "sprecher:" + BridgeControlAccounts.hash("sprecher-pass");
        Files.writeString(file, "# Konten\n" + kept + "\nkaputt ohne doppelpunkt\n");

        List<String> notes = BridgeControlAccounts.setPassword(file, "admin", "neues-passwort",
                BridgeControlAccounts.PasswordRules.DEFAULT);

        assertTrue(notes.getFirst().startsWith("Defekte Kontendatei gesichert: "), notes.toString());
        assertTrue(notes.stream().anyMatch(note -> note.contains("Zeile 3")), notes.toString());
        var contents = BridgeControlAccounts.read(file);
        assertEquals(2, contents.accounts().size());
        assertTrue(contents.problems().isEmpty());
        try (var backups = Files.list(dir)) {
            assertEquals(1, backups.filter(path -> path.getFileName().toString().contains(".defekt-")).count());
        }
        assertFalse(Files.readString(file).contains("neues-passwort"), "never plain text");
    }

    @Test
    void aNewFileIsReadableByItsOwnerOnlyAndKeepsItsRights() throws Exception {
        assumeTrue(java.nio.file.FileSystems.getDefault().supportedFileAttributeViews().contains("posix"),
                "POSIX file permissions only; Windows keeps the rights of the folder");
        Path file = dir.resolve(BridgeControlAccounts.FILE_NAME);
        BridgeControlAccounts.setPassword(file, "admin", "erstes-passwort", BridgeControlAccounts.PasswordRules.DEFAULT);
        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)),
                "#98: Bridge Control changes passwords itself, so the standard asks for 0600");
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-r-----"));
        BridgeControlAccounts.setPassword(file, "admin", "zweites-passwort", BridgeControlAccounts.PasswordRules.DEFAULT);
        assertEquals("rw-r-----", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)),
                "a rewrite never changes the rights the installer set");
    }

    @Test
    void anInvalidUserOrPasswordChangesNothing() throws Exception {
        Path file = dir.resolve(BridgeControlAccounts.FILE_NAME);
        assertThrows(IllegalArgumentException.class, () -> BridgeControlAccounts.setPassword(file, "a b", "lang-genug",
                BridgeControlAccounts.PasswordRules.DEFAULT));
        assertThrows(IllegalArgumentException.class, () -> BridgeControlAccounts.setPassword(file, "admin", "kurz",
                BridgeControlAccounts.PasswordRules.DEFAULT));
        assertFalse(Files.exists(file));
    }

    @Test
    void theInitialRandomPasswordIsLongEnough() {
        assertTrue(BridgeControlAccounts.randomPassword().length() >= 16);
    }

    static String basic(String user, String password) {
        return "Basic " + Base64.getEncoder().encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    /** #87, #13: the remedy names the command of the platform the bridge runs on. */
    @Test
    void theRemedyNamesTheCommandOfThisPlatform() {
        assertEquals("Abhilfe: sudo winlaufen-web --reset-admin-password",
                BridgeControlAccounts.remedy(HostPlatform.LINUX));
        String windows = BridgeControlAccounts.remedy(HostPlatform.WINDOWS);
        assertTrue(windows.contains("Startmenü „WinLaufen Web – Passwort ändern“"), windows);
        assertTrue(windows.contains("winlaufen-web --reset-admin-password als Administrator"), windows);
        assertTrue(windows.contains("INSTALLATION.md"), windows);
        assertFalse(windows.contains("sudo"), windows);
    }

    @Test
    void thePlatformComesFromTheOperatingSystemName() {
        assertEquals(HostPlatform.WINDOWS, HostPlatform.of("Windows 11"));
        assertEquals(HostPlatform.LINUX, HostPlatform.of("Linux"));
        assertEquals(HostPlatform.OTHER, HostPlatform.of("Mac OS X"));
        assertEquals(HostPlatform.OTHER, HostPlatform.of(""));
    }

    private static void touch(Path file, int seconds) throws Exception {
        Files.setLastModifiedTime(file, FileTime.from(Instant.now().plusSeconds(seconds)));
    }
}
