package de.winlaufen.web.bridge.control;

import de.winlaufen.web.contract.BridgeKey;

import de.winlaufen.web.bridge.source.winlaufen.ProtocolVariant;
import de.winlaufen.web.bridge.source.winlaufen.SourceDiagnostics;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import de.winlaufen.web.bridge.config.BridgeConfig;
import de.winlaufen.web.bridge.config.BridgeConfigStore;
import de.winlaufen.web.bridge.config.OutputTargetConfig;
import de.winlaufen.web.bridge.config.OutputTargetType;
import de.winlaufen.web.bridge.output.OutputTargetRuntime;
import de.winlaufen.web.bridge.startlist.CanonicalStartList;
import de.winlaufen.web.bridge.startlist.StartListImport;
import de.winlaufen.web.bridge.startlist.StartListParser;
import de.winlaufen.web.bridge.startlist.StartListStore;
import de.winlaufen.web.bridge.state.CanonicalStateStore;
import de.winlaufen.web.contract.ContractJson;
import de.winlaufen.web.contract.EventInfo;
import de.winlaufen.web.contract.ContractLimits;
import de.winlaufen.web.bridge.startlist.PublicEvent;
import de.winlaufen.web.contract.PresentationConfig;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The only organiser user interface. It binds to all local interfaces by default for trusted-LAN
 * administration and never serves the web viewer or any public state.
 */
public final class BridgeControlServer implements AutoCloseable {

    private static final int MAX_BODY_BYTES = 32_768;
    private static final int MAX_TARGETS = 32;
    /** #133: what one save may change; "all" is the whole configuration as before. */
    private static final Set<String> SAVE_SCOPES = Set.of("all", "source", "outputs", "presentation", "event");

    private final Supplier<ProtocolVariant> protocolVariant;
    private final BridgeControlAccounts accounts;
    private final Supplier<SourceDiagnostics> sourceDiagnostics;
    private final ResultAddresses resultAddresses;
    private final UpdateCheck updateCheck;
    /** #166: begins a new competition; {@code null} where a test runs the surface without it. */
    private final NewCompetition newCompetition;
    private final HttpServer server;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final CanonicalStateStore state;
    private final BridgeConfigStore store;
    private final StartListStore startLists;
    private final Supplier<BridgeConfig> config;
    private final Supplier<List<OutputTargetRuntime>> runtimes;
    private final Consumer<BridgeConfig> changed;
    /**
     * What the configuration reader had to say when it loaded the file — an unusable competition
     * time zone above all.
     *
     * <p>A mistyped zone is not a startup failure and must not be one: the bridge's job is to
     * deliver results, and every other function works. But it silently shifts every time
     * measurement by the whole offset between the intended and the fallback zone, which on a UTC
     * host is two hours. A line in the journal is not where an organiser looks, so it belongs on
     * the surface they do look at.
     */
    private final Supplier<List<String>> configNotices;

    public BridgeControlServer(String bind, int port, CanonicalStateStore state,
                               BridgeConfigStore store, StartListStore startLists,
                               Supplier<BridgeConfig> config,
                               Supplier<List<OutputTargetRuntime>> runtimes,
                               Consumer<BridgeConfig> changed,
                               Supplier<List<String>> configNotices) throws IOException {
        this(bind, port, state, store, startLists, config, runtimes, changed, configNotices,
                () -> ProtocolVariant.UNKNOWN);
    }

    public BridgeControlServer(String bind, int port, CanonicalStateStore state,
                               BridgeConfigStore store, StartListStore startLists,
                               Supplier<BridgeConfig> config,
                               Supplier<List<OutputTargetRuntime>> runtimes,
                               Consumer<BridgeConfig> changed,
                               Supplier<List<String>> configNotices,
                               Supplier<ProtocolVariant> protocolVariant) throws IOException {
        this(bind, port, state, store, startLists, config, runtimes, changed, configNotices,
                protocolVariant, null);
    }

    /**
     * @param accounts the sign-in for every write (#56); {@code null} only in tests that exercise the
     *                 surface without it. The bridge always passes the accounts file next to its
     *                 configuration.
     */
    public BridgeControlServer(String bind, int port, CanonicalStateStore state,
                               BridgeConfigStore store, StartListStore startLists,
                               Supplier<BridgeConfig> config,
                               Supplier<List<OutputTargetRuntime>> runtimes,
                               Consumer<BridgeConfig> changed,
                               Supplier<List<String>> configNotices,
                               Supplier<ProtocolVariant> protocolVariant,
                               BridgeControlAccounts accounts) throws IOException {
        this(bind, port, state, store, startLists, config, runtimes, changed, configNotices, protocolVariant,
                accounts, SourceDiagnostics::none);
    }

    /** @param sourceDiagnostics why the WinLaufen source is in its state (#22); local only */
    public BridgeControlServer(String bind, int port, CanonicalStateStore state,
                               BridgeConfigStore store, StartListStore startLists,
                               Supplier<BridgeConfig> config,
                               Supplier<List<OutputTargetRuntime>> runtimes,
                               Consumer<BridgeConfig> changed,
                               Supplier<List<String>> configNotices,
                               Supplier<ProtocolVariant> protocolVariant,
                               BridgeControlAccounts accounts,
                               Supplier<SourceDiagnostics> sourceDiagnostics) throws IOException {
        this(bind, port, state, store, startLists, config, runtimes, changed, configNotices, protocolVariant,
                accounts, sourceDiagnostics, new ResultAddresses());
    }

    /** @param resultAddresses the addresses for speakers and spectators at the top of the page (#126) */
    public BridgeControlServer(String bind, int port, CanonicalStateStore state,
                               BridgeConfigStore store, StartListStore startLists,
                               Supplier<BridgeConfig> config,
                               Supplier<List<OutputTargetRuntime>> runtimes,
                               Consumer<BridgeConfig> changed,
                               Supplier<List<String>> configNotices,
                               Supplier<ProtocolVariant> protocolVariant,
                               BridgeControlAccounts accounts,
                               Supplier<SourceDiagnostics> sourceDiagnostics,
                               ResultAddresses resultAddresses) throws IOException {
        this(bind, port, state, store, startLists, config, runtimes, changed, configNotices, protocolVariant,
                accounts, sourceDiagnostics, resultAddresses, UpdateCheck.disabled());
    }

    /** @param updateCheck whether a newer release exists (#13); only the bridge itself asks the internet */
    public BridgeControlServer(String bind, int port, CanonicalStateStore state,
                               BridgeConfigStore store, StartListStore startLists,
                               Supplier<BridgeConfig> config,
                               Supplier<List<OutputTargetRuntime>> runtimes,
                               Consumer<BridgeConfig> changed,
                               Supplier<List<String>> configNotices,
                               Supplier<ProtocolVariant> protocolVariant,
                               BridgeControlAccounts accounts,
                               Supplier<SourceDiagnostics> sourceDiagnostics,
                               ResultAddresses resultAddresses,
                               UpdateCheck updateCheck) throws IOException {
        this(bind, port, state, store, startLists, config, runtimes, changed, configNotices, protocolVariant,
                accounts, sourceDiagnostics, resultAddresses, updateCheck, null);
    }

    /** @param newCompetition the operator's new competition (#166): new stream, nothing of the old */
    public BridgeControlServer(String bind, int port, CanonicalStateStore state,
                               BridgeConfigStore store, StartListStore startLists,
                               Supplier<BridgeConfig> config,
                               Supplier<List<OutputTargetRuntime>> runtimes,
                               Consumer<BridgeConfig> changed,
                               Supplier<List<String>> configNotices,
                               Supplier<ProtocolVariant> protocolVariant,
                               BridgeControlAccounts accounts,
                               Supplier<SourceDiagnostics> sourceDiagnostics,
                               ResultAddresses resultAddresses,
                               UpdateCheck updateCheck,
                               NewCompetition newCompetition) throws IOException {
        this.newCompetition = newCompetition;
        this.resultAddresses = resultAddresses;
        this.updateCheck = updateCheck;
        this.sourceDiagnostics = sourceDiagnostics;
        this.accounts = accounts;
        this.protocolVariant = protocolVariant;
        this.state = state;
        this.store = store;
        this.startLists = startLists;
        this.config = config;
        this.runtimes = runtimes;
        this.changed = changed;
        this.configNotices = configNotices;
        this.server = HttpServer.create(new InetSocketAddress(bind, port), 0);
        this.server.setExecutor(executor);
        this.server.createContext("/", this::handle);
    }

    public void start() {
        server.start();
    }

    public int port() {
        return server.getAddress().getPort();
    }

    private void handle(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            if ("GET".equals(exchange.getRequestMethod())) {
                handleGet(exchange, path);
            } else if ("POST".equals(exchange.getRequestMethod()) && !signedIn(exchange)) {
                return;
            } else if ("POST".equals(exchange.getRequestMethod()) && "/api/v1/config".equals(path)) {
                update(exchange);
            } else if ("POST".equals(exchange.getRequestMethod())
                    && "/api/v1/startlist".equals(path)) {
                importStartList(exchange);
            } else if ("POST".equals(exchange.getRequestMethod())
                    && "/api/v1/startlist/release".equals(path)) {
                releaseHeats(exchange);
            } else if ("POST".equals(exchange.getRequestMethod()) && "/api/v1/password".equals(path)) {
                changePassword(exchange);
            } else if ("POST".equals(exchange.getRequestMethod()) && "/api/v1/update/request".equals(path)) {
                requestUpdate(exchange);
            } else if ("POST".equals(exchange.getRequestMethod()) && "/api/v1/competition/new".equals(path)
                    && newCompetition != null) {
                startNewCompetition(exchange);
            } else {
                text(exchange, 405, "Methode nicht erlaubt");
            }
        } catch (IllegalArgumentException ex) {
            json(exchange, 400, BridgeControlJson.error(ex.getMessage()));
        } catch (Exception ex) {
            json(exchange, 500, BridgeControlJson.error("Interner Fehler"));
        } finally {
            exchange.close();
        }
    }

    /**
     * Every write needs a sign-in (#56, ADR-005 point 1); reading stays open (point 2), the API
     * delivers no secret. HTTP Basic: the browser asks once and repeats the credentials itself.
     * Without a usable accounts file nobody may write, and the answer names the remedy; the
     * WinLaufen source, the transmission and every reading path keep running.
     */
    private boolean signedIn(HttpExchange exchange) throws IOException {
        if (accounts == null) {
            return true;
        }
        switch (accounts.check(exchange.getRequestHeaders().getFirst("Authorization"))) {
            case ACCEPTED -> {
                return true;
            }
            case LOCKED -> json(exchange, 503, BridgeControlJson.error("Bridge Control ist gesperrt: keine "
                    + "gültige Kontendatei. " + BridgeControlAccounts.remedy()));
            case REJECTED -> {
                exchange.getResponseHeaders().set("WWW-Authenticate",
                        "Basic realm=\"Bridge Control\", charset=\"UTF-8\"");
                json(exchange, 401, BridgeControlJson.error("Anmeldung erforderlich"));
            }
        }
        return false;
    }

    private void handleGet(HttpExchange exchange, String path) throws IOException {
        switch (path) {
            case "/" -> resource(exchange, "/bridge-control/index.html", "text/html; charset=utf-8");
            case "/assets/ui-tokens.css" -> resource(exchange, "/bridge-control/ui-tokens.css", "text/css; charset=utf-8");
            case "/assets/control.css" -> resource(exchange, "/bridge-control/control.css", "text/css; charset=utf-8");
            case "/assets/control.js" -> resource(exchange, "/bridge-control/control.js", "text/javascript; charset=utf-8");
            case "/api/v1/config" -> json(exchange, 200, BridgeControlJson.config(config.get()));
            case "/api/v1/status" -> json(exchange, 200,
                    BridgeControlJson.status(state.get(), runtimes.get(), startLists.current(),
                            state.competitionTimeZone(), state.competitionTimeZoneSource(),
                            configNotices.get(), protocolVariant.get(), sourceDiagnostics.get(),
                            currentResultAddresses(), updateCheck.view(), config.get()));
            case "/api/v1/qr" -> qrCode(exchange);
            default -> text(exchange, 404, "Nicht gefunden");
        }
    }

    private ResultAddresses.View currentResultAddresses() {
        return resultAddresses.view(config.get().targets(), runtimes.get());
    }

    /**
     * The QR code of a result address (#126). Only for an address the page offers right now, so
     * this is no general QR service; reading stays open and carries no secret.
     */
    private void qrCode(HttpExchange exchange) throws IOException {
        String query = exchange.getRequestURI().getRawQuery();
        String url = query == null ? "" : form(query).getOrDefault("url", "");
        if (!currentResultAddresses().offers(url)) {
            text(exchange, 404, "Keine angebotene Ergebnisadresse");
            return;
        }
        exchange.getResponseHeaders().set("Content-Type", "image/svg+xml; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        bytes(exchange, 200, QrSvg.of(url));
    }

    /**
     * The form of a write from this page: form-encoded, same origin, bounded size. Answers and
     * returns {@code null} when one of these does not hold.
     */
    private static Map<String, String> pageForm(HttpExchange exchange) throws IOException {
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        if (contentType == null
                || !contentType.toLowerCase(Locale.ROOT).startsWith("application/x-www-form-urlencoded")) {
            text(exchange, 415, "Formulardaten erforderlich");
            return null;
        }
        if (!sameOrigin(exchange.getRequestHeaders().getFirst("Origin"),
                exchange.getRequestHeaders().getFirst("Host"))) {
            text(exchange, 403, "Origin abgelehnt");
            return null;
        }
        byte[] body = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
        if (body.length > MAX_BODY_BYTES) {
            text(exchange, 413, "Anfrage zu groß");
            return null;
        }
        return form(new String(body, StandardCharsets.UTF_8));
    }

    /**
     * #98: the signed-in user changes their own password. The old one is checked again, so an
     * unattended open browser is not enough. The same limits apply as for
     * {@code --reset-admin-password}, and the change works without a restart. A forgotten password
     * stays a matter for the computer; there is no reset without sign-in.
     */
    private synchronized void changePassword(HttpExchange exchange) throws IOException {
        Map<String, String> form = pageForm(exchange);
        if (form == null) {
            return;
        }
        if (accounts == null) {
            json(exchange, 409, BridgeControlJson.error("Für Bridge Control ist keine Anmeldung eingerichtet."));
            return;
        }
        String user = BridgeControlAccounts.user(exchange.getRequestHeaders().getFirst("Authorization"));
        if (!accounts.matches(user, form.getOrDefault("oldPassword", ""))) {
            json(exchange, 403, BridgeControlJson.error("Das bisherige Passwort stimmt nicht."));
            return;
        }
        String next = form.getOrDefault("newPassword", "");
        if (!next.equals(form.getOrDefault("newPasswordRepeat", ""))) {
            throw new IllegalArgumentException("Die beiden neuen Passwörter stimmen nicht überein.");
        }
        List<String> notes = new ArrayList<>();
        BridgeControlAccounts.PasswordRules rules = BridgeControlAccounts.PasswordRules.fromConfig(store.path(), notes);
        notes.addAll(BridgeControlAccounts.setPassword(accounts.file(), user, next, rules));
        accounts.reloadNow();
        json(exchange, 200, BridgeControlJson.passwordChanged(user, notes));
    }

    /**
     * #13, Weg B under Windows: the signed-in operator confirmed the update in the dialog. Only at
     * this computer and from this page; the request carries nothing. It marks for a minute that
     * the confirmation was given here, and the command the page opens next reads that from the
     * status. The command installs the newest release exactly as from the Start menu, with the
     * Windows question and the competition check of the setup; nothing is executed here.
     */
    private void requestUpdate(HttpExchange exchange) throws IOException {
        if (!updateCheck.acceptsRequests()) {
            text(exchange, 404, "Nicht gefunden");
            return;
        }
        if (!exchange.getRemoteAddress().getAddress().isLoopbackAddress()) {
            json(exchange, 403, BridgeControlJson.error("Aktualisieren nur am Rechner mit Sprecher-Web"));
            return;
        }
        if (pageForm(exchange) == null) {
            return;
        }
        updateCheck.request();
        json(exchange, 200, BridgeControlJson.update(updateCheck.view()));
    }

    /** Serializes read, merge, persist and apply so simultaneous saves cannot lose other sections. */
    private synchronized void update(HttpExchange exchange) throws IOException {
        Map<String, String> form = pageForm(exchange);
        if (form == null) {
            return;
        }
        BridgeConfig old = config.get();
        // #133: Bridge Control saves each section on its own. A scope takes only its own fields
        // from the form and keeps everything else as stored; "all" is the former whole-page save.
        String scope = form.getOrDefault("scope", "all");
        if (!SAVE_SCOPES.contains(scope)) {
            throw new IllegalArgumentException("Unbekannter Speicherbereich");
        }
        boolean all = "all".equals(scope);
        // #229: the page sends the fingerprint of the section it showed. Saved elsewhere in the
        // meantime, the section is not overwritten unnoticed; the page says so, and a second save
        // knowingly replaces it. Without the field (a script, an older page) nothing is checked.
        String shown = form.get("revision");
        if (shown != null && !all && !shown.equals(BridgeControlJson.revisions(old).of(scope))) {
            json(exchange, 409, BridgeControlJson.error("Inzwischen an anderer Stelle gespeichert."));
            return;
        }
        boolean source = all || "source".equals(scope);
        boolean outputs = all || "outputs".equals(scope);
        boolean display = all || "presentation".equals(scope);
        boolean event = all || "event".equals(scope);
        PresentationConfig stored = old.presentation();
        BridgeConfig next = new BridgeConfig("WINLAUFEN",
                source ? BridgeConfigStore.validateConfiguredHost(required(form, "sourceHost"))
                        : old.sourceHost(),
                old.controlBindAddress(), old.controlPort(),
                outputs ? targets(form, old) : old.targets(),
                new PresentationConfig(
                        display ? on(form, "showClub") : stored.showClub(),
                        display ? on(form, "showAssociation") : stored.showAssociation(),
                        display ? on(form, "showNation") : stored.showNation(),
                        display ? on(form, "showShooting") : stored.showShooting(),
                        display ? on(form, "showPublicMessages") : stored.showPublicMessages(),
                        event ? event(form, old) : stored.event()),
                // A client without the field (older page, another section) keeps the stored zone:
                // the whole configuration is rewritten from what is passed here.
                !source || !form.containsKey("competitionTimeZone") ? old.competitionTimeZone()
                        : BridgeConfigStore.validateCompetitionTimeZone(form.get("competitionTimeZone")),
                // #26: a checkbox is only sent when ticked, so a saved source section without it means off.
                source ? on(form, "sourceRecording") : old.sourceRecording());
        store.save(next);
        changed.accept(next);
        logWarnings(next);
        json(exchange, 200, BridgeControlJson.config(next));
    }

    /**
     * #193: the operator's event entries. A client without the fields (an older page) keeps the
     * stored ones, like the competition time zone; an empty field means "from the competition file".
     */
    private static EventInfo event(Map<String, String> form, BridgeConfig old) {
        if (!form.containsKey("eventTitle") && !form.containsKey("eventPlace")
                && !form.containsKey("eventDate")) {
            return old.presentation().event();
        }
        for (String field : new String[]{"eventTitle", "eventPlace", "eventDate"}) {
            if (form.getOrDefault(field, "").length() > ContractLimits.MAX_START_LIST_VALUE_CHARS) {
                throw new IllegalArgumentException("Veranstaltung: höchstens "
                        + ContractLimits.MAX_START_LIST_VALUE_CHARS + " Zeichen je Feld");
            }
        }
        return PublicEvent.operator(form.get("eventTitle"), form.get("eventPlace"), form.get("eventDate"));
    }

    /**
     * Imports a WinLaufen start-list export and replaces the whole stored start list with it.
     *
     * <p>The file arrives as the raw request body with its name in the {@code name} query
     * parameter, which is the smallest shape this server can accept: {@code com.sun.net.httpserver}
     * brings no multipart parser, and hand-writing one for a single upload would be far more code
     * than the upload itself. {@code application/octet-stream} is required on purpose — it is not
     * a CORS-safelisted content type, so together with the Origin check a foreign page cannot post
     * here without a preflight this server never answers.
     *
     * <p>The supplied name is never used as a path. It only selects the format by its extension
     * and becomes the diagnostic label; the parser reduces it to a bare file name, and nothing is
     * ever written under it. The upload itself stays in memory, bounded by the parser limit, so no
     * temporary file has to be cleaned up.
     *
     * <p>Parse, validate, persist and swap happen in that order inside the store. Any failure
     * leaves the previous start list in force, which is why every error path here returns without
     * having touched it.
     */
    private void importStartList(HttpExchange exchange) throws IOException {
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        if (contentType == null
                || !contentType.toLowerCase(Locale.ROOT).startsWith("application/octet-stream")) {
            text(exchange, 415, "Startlistendatei als application/octet-stream erforderlich");
            return;
        }
        if (!sameOrigin(exchange.getRequestHeaders().getFirst("Origin"),
                exchange.getRequestHeaders().getFirst("Host"))) {
            text(exchange, 403, "Origin abgelehnt");
            return;
        }
        String name = form(exchange.getRequestURI().getRawQuery()).get("name");
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Dateiname fehlt");
        }
        byte[] data = exchange.getRequestBody().readNBytes(StartListParser.MAX_INPUT_BYTES + 1);
        if (data.length > StartListParser.MAX_INPUT_BYTES) {
            text(exchange, 413, "Startlistendatei ist größer als "
                    + StartListParser.MAX_INPUT_BYTES + " Bytes");
            return;
        }
        // Throws StartListFormatException, an IllegalArgumentException, which the handler turns
        // into a 400 carrying exactly the parser's own German message.
        StartListImport parsed = StartListParser.parse(data, name);
        CanonicalStartList adopted;
        try {
            adopted = startLists.replace(parsed);
        } catch (IOException ex) {
            // The path belongs in the bridge log, not in a browser response.
            System.out.println("WARNUNG: Startliste konnte nicht gespeichert werden: "
                    + ex.getMessage());
            json(exchange, 500, BridgeControlJson.error(
                    "Startliste konnte nicht gespeichert werden. Bisherige Startliste bleibt gültig."));
            return;
        }
        System.out.printf("Startliste übernommen: %s, %d Teilnehmer, Generation %d, gelesen als %s%n",
                adopted.sourceLabel(), adopted.entries().size(), adopted.generation(), parsed.encoding());
        json(exchange, 200, BridgeControlJson.startListResult(adopted, parsed.encoding(),
                parsed.notes()));
    }

    /**
     * #199: the operator releases heats of a start list with heat start times. The form field
     * {@code heats} lists them from 0, comma separated; empty releases none by hand. Heats with
     * results or recorded start times stay released regardless.
     */
    private void releaseHeats(HttpExchange exchange) throws IOException {
        Map<String, String> form = pageForm(exchange);
        if (form == null) {
            return;
        }
        Set<Integer> heats = new TreeSet<>();
        int count = startLists.current().heatCount();
        if (count == 0) {
            throw new IllegalArgumentException("Die Startliste hat keine Heats");
        }
        for (String part : form.getOrDefault("heats", "").split(",")) {
            if (part.isBlank()) {
                continue;
            }
            int heat;
            try {
                heat = Integer.parseInt(part.strip());
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Ungültiger Heat: " + part.strip());
            }
            if (heat < 0 || heat >= count) {
                throw new IllegalArgumentException("Ungültiger Heat: " + part.strip());
            }
            heats.add(heat);
        }
        CanonicalStartList adopted;
        try {
            // #229: the page sends the import and the operator's release it showed. A release
            // changed elsewhere or a newly imported start list is not overwritten unnoticed.
            String importedAt = form.get("importedAt");
            adopted = importedAt != null
                    ? startLists.releaseHeats(heats, importedAt, heatSet(form.getOrDefault("manual", "")))
                    : startLists.releaseHeats(heats);
            if (adopted == null) {
                json(exchange, 409, BridgeControlJson.error(
                        StartListStore.imported(startLists.current()).equals(importedAt)
                                ? "Die Freigabe wurde inzwischen an anderer Stelle geändert."
                                : "Inzwischen wurde eine andere Startliste importiert."));
                return;
            }
        } catch (IOException ex) {
            System.out.println("WARNUNG: Freigabe der Heats konnte nicht gespeichert werden: "
                    + ex.getMessage());
            json(exchange, 500, BridgeControlJson.error(
                    "Freigabe konnte nicht gespeichert werden. Bisherige Freigabe bleibt gültig."));
            return;
        }
        System.out.printf("Heats freigegeben: %s, Generation %d%n", adopted.release().released(),
                adopted.generation());
        json(exchange, 200, ContractJson.write(BridgeControlJson.startList(adopted)));
    }

    /** The heats a page saw as released by the operator, from 0, comma separated. */
    private static Set<Integer> heatSet(String value) {
        Set<Integer> heats = new TreeSet<>();
        for (String part : value.split(",")) {
            if (!part.isBlank()) {
                try {
                    heats.add(Integer.parseInt(part.strip()));
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("Ungültiger Heat: " + part.strip());
                }
            }
        }
        return heats;
    }

    /** #166: what the bridge does for the operator's new competition. */
    @FunctionalInterface
    public interface NewCompetition {
        /**
         * @param startList the start list of the new competition, or {@code null} for none
         * @return the start list now in force
         * @throws IOException if the start list could not be persisted; nothing has changed then
         */
        CanonicalStartList start(StartListImport startList) throws IOException;
    }

    /**
     * #166: the operator starts a new competition. WinLaufen sends no signal for it, so only this
     * statement can say that the results and the start list shown so far are over.
     *
     * <p>The same transport rules as the import: the optional start list is the raw body, its name
     * in the query, {@code application/octet-stream} together with the Origin check. Without a
     * name the body must be empty and no start list follows. A start list is parsed before
     * anything changes, so an unusable file leaves the previous competition and start list in
     * force; only then the bridge clears, begins a new stream and adopts the new list.
     */
    private void startNewCompetition(HttpExchange exchange) throws IOException {
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        if (contentType == null
                || !contentType.toLowerCase(Locale.ROOT).startsWith("application/octet-stream")) {
            text(exchange, 415, "Anfrage als application/octet-stream erforderlich");
            return;
        }
        if (!sameOrigin(exchange.getRequestHeaders().getFirst("Origin"),
                exchange.getRequestHeaders().getFirst("Host"))) {
            text(exchange, 403, "Origin abgelehnt");
            return;
        }
        String name = form(exchange.getRequestURI().getRawQuery()).get("name");
        byte[] data = exchange.getRequestBody().readNBytes(StartListParser.MAX_INPUT_BYTES + 1);
        if (data.length > StartListParser.MAX_INPUT_BYTES) {
            text(exchange, 413, "Startlistendatei ist größer als "
                    + StartListParser.MAX_INPUT_BYTES + " Bytes");
            return;
        }
        StartListImport parsed = null;
        if (name != null && !name.isBlank()) {
            // A StartListFormatException becomes a 400 with the parser's own message.
            parsed = StartListParser.parse(data, name);
        } else if (data.length > 0) {
            throw new IllegalArgumentException("Dateiname fehlt");
        }
        CanonicalStartList adopted;
        try {
            adopted = newCompetition.start(parsed);
        } catch (IOException ex) {
            System.out.println("WARNUNG: Neuer Wettkampf nicht begonnen, Startliste konnte nicht "
                    + "gespeichert werden: " + ex.getMessage());
            // The surface adds that the previous competition and start list stay in force.
            json(exchange, 500, BridgeControlJson.error("Startliste konnte nicht gespeichert werden"));
            return;
        }
        System.out.printf("Neuer Wettkampf begonnen; Startliste: %s%n", adopted.generation() == 0
                ? "keine" : adopted.sourceLabel() + ", " + adopted.entries().size() + " Teilnehmer");
        json(exchange, 200, BridgeControlJson.startListResult(adopted,
                parsed == null ? null : parsed.encoding(),
                parsed == null ? java.util.List.of() : parsed.notes()));
    }

    /**
     * The operator does not have to keep Bridge Control open to see an accepted risk. The texts
     * come from the same views the API returns, so log and surface can never disagree.
     */
    private static void logWarnings(BridgeConfig config) {
        for (BridgeControlJson.TargetView view : BridgeControlJson.views(config)) {
            if (view.transportWarning() != null) {
                System.out.println("WARNUNG: Output Target \"" + view.id() + "\": "
                        + view.transportWarning());
            }
        }
    }

    static List<OutputTargetConfig> targets(Map<String, String> form, BridgeConfig old) {
        int count = Integer.parseInt(required(form, "targetCount"));
        if (count < 0 || count > MAX_TARGETS) {
            throw new IllegalArgumentException("Zu viele Targets");
        }
        List<OutputTargetConfig> targets = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            String prefix = "target." + index + ".";
            String id = required(form, prefix + "id");
            OutputTargetType type = OutputTargetType.valueOf(required(form, prefix + "type"));
            String secret = form.getOrDefault(prefix + "secret", "");
            if (secret.isBlank()) {
                secret = old.targets().stream()
                        .filter(target -> target.id().equals(id))
                        .map(OutputTargetConfig::secret)
                        .findFirst()
                        .orElseGet(() -> secretForNewTarget(type, id));
            }
            targets.add(new OutputTargetConfig(id, type,
                    "on".equals(form.get(prefix + "enabled")),
                    URI.create(required(form, prefix + "endpoint")),
                    required(form, prefix + "channelId"),
                    secret));
        }
        return targets;
    }

    /**
     * A new target is created with the address alone; the bridge gives it a key of its own (#14).
     * The live server accepts it after the operator approved its short id once.
     */
    private static String secretForNewTarget(OutputTargetType type, String id) {
        return BridgeKey.generate();
    }

    /** Same-origin check for the configuration form; a missing or foreign Origin is rejected. */
    static boolean sameOrigin(String origin, String host) {
        if (origin == null || host == null) {
            return false;
        }
        try {
            URI parsed = URI.create(origin);
            return "http".equalsIgnoreCase(parsed.getScheme())
                    && parsed.getHost() != null
                    && hostOnly(parsed.getHost()).equalsIgnoreCase(hostOnly(host));
        } catch (Exception ex) {
            return false;
        }
    }

    /** Strips an optional port and IPv6 brackets, so {@code [::1]:44442} matches {@code [::1]}. */
    static String hostOnly(String value) {
        String host = value;
        if (host.startsWith("[")) {
            int end = host.indexOf(']');
            return end > 0 ? host.substring(1, end) : host;
        }
        int colon = host.lastIndexOf(':');
        return colon > 0 && host.indexOf(':') == colon ? host.substring(0, colon) : host;
    }

    private static boolean on(Map<String, String> form, String key) {
        return "on".equals(form.get(key));
    }

    private static String required(Map<String, String> form, String key) {
        String value = form.get(key);
        if (value == null) {
            throw new IllegalArgumentException("Feld fehlt: " + key);
        }
        return value;
    }

    /** Decodes a form body or a query string; an absent query yields no values. */
    private static Map<String, String> form(String body) {
        Map<String, String> values = new HashMap<>();
        if (body == null || body.isEmpty()) {
            return values;
        }
        for (String pair : body.split("&")) {
            String[] parts = pair.split("=", 2);
            values.put(URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
                    URLDecoder.decode(parts.length > 1 ? parts[1] : "", StandardCharsets.UTF_8));
        }
        return values;
    }

    private static void resource(HttpExchange exchange, String name, String type) throws IOException {
        try (InputStream input = BridgeControlServer.class.getResourceAsStream(name)) {
            if (input == null) {
                text(exchange, 404, "Nicht gefunden");
                return;
            }
            byte[] bytes = input.readAllBytes();
            exchange.getResponseHeaders().set("Content-Type", type);
            exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }

    private static void json(HttpExchange exchange, int status, String value) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        bytes(exchange, status, value);
    }

    private static void text(HttpExchange exchange, int status, String value) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        bytes(exchange, status, value);
    }

    private static void bytes(HttpExchange exchange, int status, String value) throws IOException {
        byte[] encoded = value.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, encoded.length);
        exchange.getResponseBody().write(encoded);
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
    }
}
