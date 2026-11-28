package de.winlaufen.web.liveserver.config;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Purely technical live-server deployment configuration. It contains nothing an organiser
 * configures and is never delivered to browsers.
 *
 * <p>The ingest secret must never be passed on the command line: process arguments are readable
 * by every local account. The installers therefore hand over only non-secret values as
 * {@code -D} arguments, and the secret reaches the process another way — on Linux through the
 * service environment ({@code WINLAUFEN_LIVE_SECRET} from {@code live-server.env}), on Windows
 * through the file named by {@code winlaufen.live.config}.
 */
public record LiveServerConfig(String httpBindAddress, int httpPort, String webSocketBindAddress,
                               int webSocketPort, String channelId, String ingestSecret,
                               Path approvalsFile, Path pendingFile) {

    /**
     * The former, publicly known prototype secret. It is no longer accepted (#34); it is only
     * recognised, so that a configuration still naming it can be reported.
     */
    public static final String DEFAULT_INGEST_SECRET = "local-development-secret";

    /** Names a properties file with {@code winlaufen.live.*} keys. Not itself a secret. */
    public static final String CONFIG_FILE_PROPERTY = "winlaufen.live.config";

    /** The service environment variable that carries the secret on Linux. */
    public static final String SECRET_ENVIRONMENT_VARIABLE = "WINLAUFEN_LIVE_SECRET";

    private static final Pattern FILE_ENTRY = Pattern.compile("^\\s*([^#=]+)=(.*)$");
    private static final Pattern CHANNEL_ID = Pattern.compile("[A-Za-z0-9._-]{1,128}");
    private static final int MIN_SECRET_CHARS = 8;

    public LiveServerConfig {
        if (channelId == null || !CHANNEL_ID.matcher(channelId).matches()) {
            throw new IllegalArgumentException("Ungültige Channel-ID");
        }
        if (ingestSecret != null && ingestSecret.length() < MIN_SECRET_CHARS) {
            throw new IllegalArgumentException("Ingest-Secret zu kurz");
        }
    }

    /** Configuration without approval files, as development and tests use it. */
    public LiveServerConfig(String httpBindAddress, int httpPort, String webSocketBindAddress,
                            int webSocketPort, String channelId, String ingestSecret) {
        this(httpBindAddress, httpPort, webSocketBindAddress, webSocketPort, channelId, ingestSecret,
                null, null);
    }

    public static LiveServerConfig system() {
        return from(System.getProperties(), System.getenv());
    }

    /**
     * Resolves every value in this order: an explicit {@code -D} property (development), then the
     * configuration file, then — for the secret only — the service environment. Without any of
     * them there is no explicit secret; bridges are then accepted only after approval (#14).
     */
    static LiveServerConfig from(Properties system, Map<String, String> environment) {
        Properties file = file(system.getProperty(CONFIG_FILE_PROPERTY));
        Function<String, String> value = key -> system.getProperty(key, file.getProperty(key));
        String secret = value.apply("winlaufen.live.secret");
        if (secret == null) {
            secret = environment.get(SECRET_ENVIRONMENT_VARIABLE);
        }
        if (secret != null && secret.isBlank()) {
            secret = null;
        }
        String approvals = value.apply("winlaufen.live.approvals");
        String pending = value.apply("winlaufen.live.pending");
        return new LiveServerConfig(
                text("winlaufen.live.http.bind", "0.0.0.0", value),
                port("winlaufen.live.http.port", 44440, value),
                text("winlaufen.live.websocket.bind", "0.0.0.0", value),
                port("winlaufen.live.websocket.port", 44441, value),
                text("winlaufen.live.channel", "local", value),
                secret,
                approvals == null || approvals.isBlank() ? null : Path.of(approvals),
                pending == null || pending.isBlank() ? null : Path.of(pending));
    }

    /** The configuration still names the former prototype secret, which is no longer accepted. */
    public boolean namesFormerDefaultSecret() {
        return DEFAULT_INGEST_SECRET.equals(ingestSecret);
    }

    /**
     * Reads the file line by line exactly as the Windows installer used to expand it into
     * {@code -D} arguments — {@code key=value}, both trimmed, {@code #} lines ignored, no escape
     * processing — so that an existing value, including one with a backslash, means the same
     * after the upgrade.
     */
    private static Properties file(String path) {
        Properties properties = new Properties();
        if (path == null || path.isBlank()) {
            return properties;
        }
        String text;
        try {
            text = decode(Files.readAllBytes(Path.of(path)));
        } catch (IOException e) {
            throw new IllegalArgumentException("Live-Server-Konfiguration nicht lesbar: " + path, e);
        }
        for (String line : text.split("\\R")) {
            Matcher entry = FILE_ENTRY.matcher(line);
            if (entry.matches()) {
                properties.setProperty(entry.group(1).trim(), entry.group(2).trim());
            }
        }
        return properties;
    }

    /**
     * UTF-8 with or without byte-order mark, otherwise Windows-1252: a file saved again in an
     * editor's ANSI encoding is read as Windows PowerShell read it before.
     */
    private static String decode(byte[] bytes) {
        int start = bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB
                && (bytes[2] & 0xFF) == 0xBF ? 3 : 0;
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes, start, bytes.length - start)).toString();
        } catch (CharacterCodingException e) {
            return new String(bytes, Charset.forName("windows-1252"));
        }
    }

    private static String text(String key, String fallback, Function<String, String> value) {
        String text = value.apply(key);
        return text == null ? fallback : text;
    }

    /** An unparsable value falls back to the default, as {@code Integer.getInteger} always did. */
    private static int port(String key, int fallback, Function<String, String> value) {
        String text = value.apply(key);
        int port;
        try {
            port = text == null ? fallback : Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            port = fallback;
        }
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Ungültiger Port: " + key);
        }
        return port;
    }
}
