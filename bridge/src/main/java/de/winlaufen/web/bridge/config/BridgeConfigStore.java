package de.winlaufen.web.bridge.config;

import de.winlaufen.web.contract.BridgeKey;
import de.winlaufen.web.contract.CompetitionTimeZoneSource;
import de.winlaufen.web.bridge.startlist.PublicEvent;
import de.winlaufen.web.contract.EventInfo;
import de.winlaufen.web.contract.PresentationConfig;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.IDN;
import java.net.URI;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * Loads and stores the organiser configuration as {@code java.util.Properties}.
 *
 * <p>A pre-modular configuration is migrated deterministically: source host and presentation
 * values are carried over and the former exclusive LOCAL output mode becomes the first regular
 * output target. Deployment parameters that now belong to the separate live-server process cannot
 * be migrated into this file and are reported as upgrade notices instead of being dropped silently.
 */
public final class BridgeConfigStore {

    /** The former, publicly known prototype key. It is replaced on load (#34) and only recognised. */
    public static final String DEFAULT_LOCAL_SECRET = "local-development-secret";

    public static final int DEFAULT_LIVE_WEBSOCKET_PORT = 44441;
    public static final int DEFAULT_LIVE_HTTP_PORT = 44440;
    /** Key of the competition time zone in {@code bridge.properties}. */
    public static final String COMPETITION_TIMEZONE_KEY = "competition.timezone";
    /** #26: whether the WinLaufen stream is recorded; absent means off. */
    public static final String SOURCE_RECORDING_KEY = "source.recording";

    /** Older equivalent as a system property; still honoured when the file says nothing. */
    public static final String COMPETITION_TIMEZONE_PROPERTY = "winlaufen.competition.timezone";

    public static final int DEFAULT_CONTROL_PORT = 44442;

    /** #193: the event entered by the operator in Bridge Control. */
    static final String EVENT_TITLE_KEY = "presentation.eventTitle";
    static final String EVENT_PLACE_KEY = "presentation.eventPlace";
    static final String EVENT_DATE_KEY = "presentation.eventDate";
    public static final String DEFAULT_CONTROL_BIND = "0.0.0.0";

    private static final int FORMER_DEFAULT_LIVE_HTTP_PORT = 8080;
    private static final int FORMER_DEFAULT_LIVE_WEBSOCKET_PORT = 8081;
    private static final URI FORMER_DEFAULT_LOCAL_ENDPOINT =
            URI.create("ws://127.0.0.1:8081/bridge/v1/channels/local");
    private static final URI DEFAULT_LOCAL_ENDPOINT =
            URI.create("ws://127.0.0.1:44441/bridge/v1/channels/local");

    private static final Pattern HOST = Pattern.compile("[A-Za-z0-9](?:[A-Za-z0-9._:-]{0,251}[A-Za-z0-9])?");
    private static final int MAX_HOST_CHARS = 253;

    private final Path path;

    public BridgeConfigStore(Path path) {
        this.path = path;
    }

    /**
     * System property that moves the organiser configuration out of the user home. A system
     * service installation points it at a machine-wide file such as
     * {@code /etc/winlaufen-web/bridge.properties}.
     */
    public static final String CONFIG_PATH_PROPERTY = "winlaufen.bridge.config";

    public static BridgeConfigStore inUserHome() {
        return new BridgeConfigStore(
                Path.of(System.getProperty("user.home"), ".winlaufen-web", "config.properties"));
    }

    /**
     * The configured location, or the user-home default when {@link #CONFIG_PATH_PROPERTY} is
     * unset. The file format is identical in both cases.
     */
    public static BridgeConfigStore fromSystemProperties() {
        String configured = System.getProperty(CONFIG_PATH_PROPERTY);
        if (configured == null || configured.isBlank()) {
            return inUserHome();
        }
        return new BridgeConfigStore(Path.of(configured.trim()));
    }

    public Path path() {
        return path;
    }

    /**
     * Configuration plus any operator-visible notices produced while migrating an old file.
     * {@code keysCreated} says that the bridge replaced a missing or former default target key
     * by its own; the caller saves the configuration so that the key stays the same (#14).
     */
    public record LoadResult(BridgeConfig config, List<String> notices, boolean keysCreated) { }

    public BridgeConfig load() throws IOException {
        return loadWithNotices().config();
    }

    public LoadResult loadWithNotices() throws IOException {
        Properties values = new Properties();
        if (Files.exists(path)) {
            try (InputStream input = Files.newInputStream(path)) {
                values.load(input);
            }
        }
        List<String> notices = new ArrayList<>();
        boolean[] created = {false};
        String host = validateConfiguredHost(
                values.getProperty("source.host", values.getProperty("winlaufen.host", "localhost")));
        int count = integer(values.getProperty("outputs.count"), -1);

        List<OutputTargetConfig> targets = new ArrayList<>();
        if (count < 0) {
            targets.add(migrateLegacyLocalTarget(values, notices, created));
        } else {
            for (int index = 0; index < count; index++) {
                targets.add(target(values, index, notices, created));
            }
        }

        List<OutputTargetConfig> keyed = new ArrayList<>(targets.size());
        for (OutputTargetConfig target : targets) {
            keyed.add(withOwnKey(target, notices, created));
        }
        boolean keysCreated = created[0];

        BridgeConfig config = new BridgeConfig("WINLAUFEN", host,
                values.getProperty("bridge.control.bind", DEFAULT_CONTROL_BIND),
                controlPort(values.getProperty("bridge.control.port"), notices),
                keyed, presentation(values), competitionTimeZone(values, notices),
                bool(values, SOURCE_RECORDING_KEY, false));
        return new LoadResult(config, List.copyOf(notices), keysCreated);
    }

    /**
     * #34: the former, publicly known default key is replaced by a key of this bridge. The live
     * server then shows it as waiting until the operator approves it once; on a single computer
     * the installer does that. Nobody types or transfers a key.
     */
    private static OutputTargetConfig withOwnKey(OutputTargetConfig target, List<String> notices,
                                                 boolean[] created) {
        if (!DEFAULT_LOCAL_SECRET.equals(target.secret())) {
            return target;
        }
        String key = BridgeKey.generate();
        created[0] = true;
        notices.add("Output Target \"" + target.id() + "\": eigener Verbindungsschlüssel erzeugt, Kennung "
                + BridgeKey.id(key) + ". Der frühere Standardschlüssel wird nicht mehr angenommen; "
                + "am Live Server einmal freigeben (" + OutputTargetConfig.approvalHint(BridgeKey.id(key)) + ").");
        return new OutputTargetConfig(target.id(), target.type(), target.enabled(), target.endpoint(),
                target.channelId(), key);
    }

    /**
     * Turns the former exclusive LOCAL output mode into a regular output target. The old browser
     * WebSocket port is reused for the local ingest endpoint; the old HTTP port now belongs to the
     * live-server process and is reported instead of silently discarded. Exact former default
     * ports are migrated to the fixed current network contract, while individual values remain.
     */
    private static OutputTargetConfig migrateLegacyLocalTarget(Properties values, List<String> notices,
                                                               boolean[] created) {
        boolean legacy = values.getProperty("winlaufen.host") != null
                || values.getProperty("output.mode") != null
                || values.getProperty("websocket.port") != null
                || values.getProperty("http.port") != null;

        int webSocketPort = migratedLegacyPort(values.getProperty("websocket.port"),
                DEFAULT_LIVE_WEBSOCKET_PORT, FORMER_DEFAULT_LIVE_WEBSOCKET_PORT);
        int httpPort = migratedLegacyPort(values.getProperty("http.port"),
                DEFAULT_LIVE_HTTP_PORT, FORMER_DEFAULT_LIVE_HTTP_PORT);

        if (legacy) {
            notices.add("Alte Konfiguration übernommen: LOCAL wurde zum Output Target \"local\".");
            if (webSocketPort != DEFAULT_LIVE_WEBSOCKET_PORT || httpPort != DEFAULT_LIVE_HTTP_PORT) {
                notices.add("Die früheren Webports gehören jetzt zum Live-Server-Prozess. "
                        + "Starte ihn mit: -Dwinlaufen.live.http.port=" + httpPort
                        + " -Dwinlaufen.live.websocket.port=" + webSocketPort);
            }
            String mode = values.getProperty("output.mode");
            if (mode != null && !"LOCAL".equals(mode)) {
                notices.add("Früherer Output-Modus \"" + mode
                        + "\" war in v0.1 nicht aktiv und wurde als LOCAL-Target übernommen.");
            }
        }
        return new OutputTargetConfig("local", OutputTargetType.LOCAL, true,
                URI.create("ws://127.0.0.1:" + webSocketPort + "/bridge/v1/channels/local"),
                "local", localKey(values, created));
    }

    /** Without any file there is no key yet; the bridge creates its own, silently. */
    private static String localKey(Properties values, boolean[] created) {
        return ownKeyIfAbsent(values.getProperty("local.secret"), created);
    }

    /**
     * The competition time zone, if the organiser set one.
     *
     * <p>The file wins over the system property of the same purpose. The property is the older,
     * documented way and stays usable for a dev run or a test, but a stray {@code -D} on a service
     * unit must not silently override what an operator wrote into the configuration.
     *
     * <p>An unusable value is reported and treated as unset rather than failing the start: the
     * bridge's job is to deliver results. It then falls back to Sprecher-Web's own default for
     * WinLaufen, never to the zone of this machine — a typo must not silently turn into whatever
     * zone the computer happens to be set to.
     */
    /**
     * Checks a zone entered in Bridge Control (#23). Empty means: Sprecher-Web's default for
     * WinLaufen. Anything else must be a zone id Java knows, or the save is refused.
     */
    public static String validateCompetitionTimeZone(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return ZoneId.of(value.trim()).getId();
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("Unbekannte Wettkampf-Zeitzone \"" + value.trim()
                    + "\" (Form Kontinent/Stadt, z. B. Europe/Berlin)");
        }
    }

    private static String competitionTimeZone(Properties values, List<String> notices) {
        String configured = values.getProperty(COMPETITION_TIMEZONE_KEY);
        if (configured == null || configured.isBlank()) {
            configured = System.getProperty(COMPETITION_TIMEZONE_PROPERTY);
        }
        if (configured == null || configured.isBlank()) {
            return null;
        }
        try {
            return ZoneId.of(configured.trim()).getId();
        } catch (RuntimeException ex) {
            notices.add("Ungültige Wettkampf-Zeitzone \"" + configured.trim()
                    + "\". Es wird der WinLaufen-Standard \""
                    + CompetitionTimeZoneSource.APPLICATION_DEFAULT_ZONE + "\" verwendet. "
                    + "Einstellbar in Bridge Control im Abschnitt „WinLaufen“.");
            return null;
        }
    }

    private static PresentationConfig presentation(Properties values) {
        return new PresentationConfig(
                bool(values, "presentation.showClub", bool(values, "public.showClub", true)),
                bool(values, "presentation.showAssociation", bool(values, "public.showAssociation", true)),
                bool(values, "presentation.showNation", bool(values, "public.showNation", false)),
                bool(values, "presentation.showShooting", bool(values, "public.showShooting", true)),
                bool(values, "presentation.showMessages", bool(values, "public.showMessages", false)),
                // #193: only what the operator entered; the bridge adds the competition file's
                // values when it publishes (PublicEvent).
                PublicEvent.operator(values.getProperty(EVENT_TITLE_KEY),
                        values.getProperty(EVENT_PLACE_KEY), values.getProperty(EVENT_DATE_KEY)));
    }

    /** #193: only an operator entry is stored; a value from the competition file is not configuration. */
    private static void setOperatorValue(Properties values, String key, String value, String origin) {
        if (EventInfo.OPERATOR.equals(origin) && !value.isEmpty()) {
            values.setProperty(key, value);
        }
    }

    public void save(BridgeConfig config) throws IOException {
        validateConfiguredHost(config.sourceHost());
        Properties values = new Properties();
        values.setProperty("config.version", "2");
        values.setProperty("source.type", config.sourceType());
        values.setProperty("source.host", config.sourceHost());
        values.setProperty("bridge.control.bind", config.controlBindAddress());
        values.setProperty("bridge.control.port", Integer.toString(config.controlPort()));
        if (config.competitionTimeZone() != null) {
            values.setProperty(COMPETITION_TIMEZONE_KEY, config.competitionTimeZone());
        }
        if (config.sourceRecording()) {
            values.setProperty(SOURCE_RECORDING_KEY, "true");
        }
        values.setProperty("outputs.count", Integer.toString(config.targets().size()));
        for (int index = 0; index < config.targets().size(); index++) {
            OutputTargetConfig target = config.targets().get(index);
            String prefix = "outputs." + index + ".";
            values.setProperty(prefix + "id", target.id());
            values.setProperty(prefix + "type", target.type().name());
            values.setProperty(prefix + "enabled", Boolean.toString(target.enabled()));
            values.setProperty(prefix + "endpoint", target.endpoint().toString());
            values.setProperty(prefix + "channelId", target.channelId());
            values.setProperty(prefix + "secret", target.secret());
        }
        PresentationConfig presentation = config.presentation();
        values.setProperty("presentation.showClub", Boolean.toString(presentation.showClub()));
        values.setProperty("presentation.showAssociation", Boolean.toString(presentation.showAssociation()));
        values.setProperty("presentation.showNation", Boolean.toString(presentation.showNation()));
        values.setProperty("presentation.showShooting", Boolean.toString(presentation.showShooting()));
        values.setProperty("presentation.showMessages", Boolean.toString(presentation.showPublicMessages()));
        EventInfo event = presentation.event();
        if (event != null) {
            setOperatorValue(values, EVENT_TITLE_KEY, event.title(), event.origins().title());
            setOperatorValue(values, EVENT_PLACE_KEY, event.place(), event.origins().place());
            setOperatorValue(values, EVENT_DATE_KEY, event.date(), event.origins().date());
        }
        keepOperatorKeys(values);
        writeAtomically(values);
    }

    /**
     * Keys the bridge does not interpret itself but an operator sets by hand: the password limits
     * of Bridge Control (#56). Saving from Bridge Control must not drop them.
     */
    static final List<String> OPERATOR_KEYS = List.of("auth.password_min_length", "auth.password_max_length");

    private void keepOperatorKeys(Properties values) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        Properties previous = new Properties();
        try (InputStream input = Files.newInputStream(path)) {
            previous.load(input);
        }
        for (String key : OPERATOR_KEYS) {
            String value = previous.getProperty(key);
            if (value != null) {
                values.setProperty(key, value);
            }
        }
    }

    private void writeAtomically(Properties values) throws IOException {
        Files.createDirectories(path.getParent());
        Path temporary = Files.createTempFile(path.getParent(), "config", ".tmp");
        try (OutputStream output = Files.newOutputStream(temporary)) {
            values.store(output, "WinLaufen Web Bridge");
        }
        try {
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static OutputTargetConfig target(Properties values, int index, List<String> notices,
                                             boolean[] created) {
        String prefix = "outputs." + index + ".";
        URI endpoint = URI.create(required(values, prefix + "endpoint"));
        if (FORMER_DEFAULT_LOCAL_ENDPOINT.equals(endpoint)) {
            endpoint = DEFAULT_LOCAL_ENDPOINT;
            notices.add("Früherer lokaler Ingest-Default auf Port 44441 migriert.");
        }
        return new OutputTargetConfig(
                required(values, prefix + "id"),
                OutputTargetType.valueOf(required(values, prefix + "type")),
                bool(values, prefix + "enabled", false),
                endpoint,
                required(values, prefix + "channelId"),
                ownKeyIfAbsent(values.getProperty(prefix + "secret"), created));
    }

    /** A target written by hand without a key gets one of this bridge, like a new target in Bridge Control. */
    private static String ownKeyIfAbsent(String configured, boolean[] created) {
        if (configured != null && !configured.isBlank()) {
            return configured;
        }
        created[0] = true;
        return BridgeKey.generate();
    }

    /** Empty means the remote source is not configured; it is never a connection host. */
    public static String validateConfiguredHost(String raw) {
        return "".equals(raw) ? "" : validateHost(raw);
    }

    public static String validateHost(String raw) {
        if (raw == null || raw.isBlank() || !raw.equals(raw.trim())
                || raw.contains("/") || raw.contains("%")) {
            throw new IllegalArgumentException("Ungültiger WinLaufen-Host");
        }
        String ascii = IDN.toASCII(raw);
        if (ascii.length() > MAX_HOST_CHARS || !HOST.matcher(ascii).matches()) {
            throw new IllegalArgumentException("Ungültiger WinLaufen-Host");
        }
        return raw;
    }

    private static String required(Properties values, String key) {
        String value = values.getProperty(key);
        if (value == null) {
            throw new IllegalArgumentException("Fehlende Konfiguration: " + key);
        }
        return value;
    }

    private static boolean bool(Properties values, String key, boolean fallback) {
        String value = values.getProperty(key);
        return value == null ? fallback : Boolean.parseBoolean(value);
    }

    private static int integer(String value, int fallback) {
        try {
            return value == null ? fallback : Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    /** #32: an unusable port is reported instead of silently replaced by the default. */
    private static int controlPort(String value, List<String> notices) {
        int port = port(value, DEFAULT_CONTROL_PORT);
        if (value != null && !value.isBlank() && !Integer.toString(port).equals(value.trim())) {
            notices.add("Ungültiger bridge.control.port \"" + value.trim() + "\"; Bridge Control verwendet "
                    + DEFAULT_CONTROL_PORT + ".");
        }
        return port;
    }

    private static int port(String value, int fallback) {
        int parsed = integer(value, fallback);
        return parsed > 0 && parsed <= 65535 ? parsed : fallback;
    }

    private static int migratedLegacyPort(String value, int currentDefault, int formerDefault) {
        int parsed = port(value, currentDefault);
        return parsed == formerDefault ? currentDefault : parsed;
    }
}
