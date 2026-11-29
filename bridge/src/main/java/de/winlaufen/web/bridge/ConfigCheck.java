package de.winlaufen.web.bridge;

import de.winlaufen.web.bridge.config.BridgeConfigStore;
import de.winlaufen.web.bridge.control.BridgeControlAccounts;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * {@code --check} of the bridge (#12): reads {@code bridge.properties} and the accounts file of
 * Bridge Control with the code the service uses, changes nothing and prints no secret.
 *
 * <p>Return codes as for every administration command: 0 valid, 1 technical error (a file cannot
 * be read), 2 invalid configuration.
 */
final class ConfigCheck {

    private ConfigCheck() { }

    static int run(Path config, PrintStream out) {
        if (!Files.exists(config)) {
            out.println("FEHLER: Konfiguration fehlt: " + config);
            return 2;
        }
        if (!Files.isReadable(config)) {
            out.println("FEHLER: Konfiguration nicht lesbar: " + config);
            return 1;
        }
        int result = 0;
        try {
            BridgeConfigStore.LoadResult loaded = new BridgeConfigStore(config).loadWithNotices();
            out.println("OK: " + config + " · " + loaded.config().targets().size() + " Übertragungsziel(e)"
                    + " · Bridge Control " + loaded.config().controlBindAddress() + ":" + loaded.config().controlPort());
            loaded.notices().forEach(notice -> out.println("  HINWEIS: " + notice));
            if (loaded.keysCreated()) {
                out.println("  HINWEIS: Ein Ziel hat noch keinen eigenen Schlüssel; die Bridge legt ihn beim "
                        + "nächsten Start an. Danach am Live Server freigeben.");
            }
        } catch (IOException unreadable) {
            out.println("FEHLER: " + config + " nicht lesbar: " + unreadable.getMessage());
            return 1;
        } catch (RuntimeException invalid) {
            out.println("FEHLER: " + config + ": " + invalid.getMessage());
            return 2;
        }
        result = Math.max(result, passwordRules(config, out));
        return combine(result, accounts(BridgeControlAccounts.nextTo(config), out));
    }

    private static int passwordRules(Path config, PrintStream out) {
        Properties values = new Properties();
        try (InputStream input = Files.newInputStream(config)) {
            values.load(input);
        } catch (IOException unreadable) {
            out.println("FEHLER: " + config + " nicht lesbar: " + unreadable.getMessage());
            return 1;
        }
        List<String> problems = new ArrayList<>();
        BridgeControlAccounts.PasswordRules.of(values.getProperty("auth.password_min_length"),
                values.getProperty("auth.password_max_length"), problems);
        problems.forEach(problem -> out.println("FEHLER: " + config + ": " + problem));
        return problems.isEmpty() ? 0 : 2;
    }

    private static int accounts(Path file, PrintStream out) {
        try {
            BridgeControlAccounts.Contents contents = BridgeControlAccounts.read(file);
            if (!contents.present()) {
                out.println("HINWEIS: Keine Kontendatei (" + file + "); Speichern in Bridge Control ist gesperrt. "
                        + "Abhilfe: winlaufen-web --reset-admin-password");
                return 0;
            }
            contents.problems().forEach(problem -> out.println("HINWEIS: " + file + ": " + problem));
            if (contents.accounts().isEmpty()) {
                out.println("HINWEIS: Kein gültiges Konto in " + file + "; Speichern in Bridge Control ist gesperrt.");
            } else {
                out.println("OK: " + file + " · " + contents.accounts().size() + " Konto/Konten");
            }
            return 0;
        } catch (IOException unreadable) {
            out.println("FEHLER: " + file + " nicht lesbar: " + unreadable.getMessage());
            return 1;
        }
    }

    /** An invalid configuration outranks a technical error; both outrank success. */
    static int combine(int first, int second) {
        return first == 2 || second == 2 ? 2 : Math.max(first, second);
    }
}
