package de.winlaufen.web.bridge;

import de.winlaufen.web.bridge.control.BridgeControlAccounts;

import java.io.Console;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

/**
 * Account administration of Bridge Control (#56): {@code --reset-admin-password [BENUTZER]} for the
 * operator and {@code --create-initial-account} for the installer. {@code winlaufen-web} calls
 * them with the configuration path of the installation.
 *
 * <p>Return codes as the standard requires: 0 changed, 1 not changed, 2 invalid parameters. The
 * password is read hidden and twice, never as an argument, a variable or a file; without a
 * terminal nothing changes. Output names user and file, never password or hash — except the one
 * generated initial password, which the installer shows exactly once.
 */
final class AccountCommand {

    private AccountCommand() { }

    static int run(String[] args, Path bridgeConfig, Console console, PrintStream out, PrintStream err) {
        Path file = BridgeControlAccounts.nextTo(bridgeConfig);
        List<String> problems = new ArrayList<>();
        BridgeControlAccounts.PasswordRules rules = rules(bridgeConfig, problems);
        problems.forEach(problem -> err.println("Hinweis: " + problem));
        try {
            if (args.length >= 1 && args.length <= 2 && "--reset-admin-password".equals(args[0])) {
                return reset(file, args.length == 2 ? args[1] : BridgeControlAccounts.ADMIN, rules, console, out, err);
            }
            if (args.length == 1 && "--create-initial-account".equals(args[0])) {
                return createInitial(file, out);
            }
            err.println("Verwendung: --reset-admin-password [BENUTZER] | --create-initial-account");
            return 2;
        } catch (IllegalArgumentException invalid) {
            err.println(invalid.getMessage());
            return 2;
        } catch (IOException failure) {
            err.println("Kontendatei nicht schreibbar: " + failure.getMessage());
            return 1;
        }
    }

    private static int reset(Path file, String user, BridgeControlAccounts.PasswordRules rules, Console console,
                             PrintStream out, PrintStream err) throws IOException {
        if (console == null) {
            err.println("Kein Terminal: Das Passwort wird nur verdeckt am Terminal eingegeben. Nichts geändert.");
            return 1;
        }
        out.println("Neues Passwort für " + user + " (" + rules.min() + " bis " + rules.max() + " Zeichen).");
        char[] first = console.readPassword("Passwort: ");
        char[] second = console.readPassword("Wiederholen: ");
        try {
            if (first == null || second == null || !Arrays.equals(first, second)) {
                err.println("Die Eingaben stimmen nicht überein. Nichts geändert.");
                return 1;
            }
            List<String> notes = BridgeControlAccounts.setPassword(file, user, new String(first), rules);
            notes.forEach(out::println);
            out.println("Passwort für " + user + " gesetzt: " + file);
            return 0;
        } finally {
            if (first != null) {
                Arrays.fill(first, '\0');
            }
            if (second != null) {
                Arrays.fill(second, '\0');
            }
        }
    }

    /** Only when there is no usable account yet; an existing installation keeps its accounts. */
    private static int createInitial(Path file, PrintStream out) throws IOException {
        if (!BridgeControlAccounts.read(file).accounts().isEmpty()) {
            out.println("Konten von Bridge Control vorhanden: " + file);
            return 1;
        }
        String password = BridgeControlAccounts.randomPassword();
        BridgeControlAccounts.setPassword(file, BridgeControlAccounts.ADMIN, password,
                BridgeControlAccounts.PasswordRules.DEFAULT);
        out.println("Bridge Control: Benutzer " + BridgeControlAccounts.ADMIN + ", Passwort " + password);
        return 0;
    }

    private static BridgeControlAccounts.PasswordRules rules(Path bridgeConfig, List<String> problems) {
        Properties values = new Properties();
        if (Files.isReadable(bridgeConfig)) {
            try (InputStream input = Files.newInputStream(bridgeConfig)) {
                values.load(input);
            } catch (IOException unreadable) {
                problems.add("Konfiguration nicht lesbar (" + bridgeConfig + "); es gelten die Standardgrenzen.");
            }
        }
        return BridgeControlAccounts.PasswordRules.of(values.getProperty("auth.password_min_length"),
                values.getProperty("auth.password_max_length"), problems);
    }
}
