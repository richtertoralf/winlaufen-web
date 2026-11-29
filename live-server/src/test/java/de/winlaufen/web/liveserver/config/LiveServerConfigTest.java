package de.winlaufen.web.liveserver.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiveServerConfigTest {

    @BeforeEach
    void clearPropertiesBeforeTest() {
        clearProperties();
    }

    @AfterEach
    void clearPropertiesAfterTest() {
        clearProperties();
    }

    private void clearProperties() {
        System.clearProperty("winlaufen.live.http.bind");
        System.clearProperty("winlaufen.live.http.port");
        System.clearProperty("winlaufen.live.websocket.bind");
        System.clearProperty("winlaufen.live.websocket.port");
        System.clearProperty("winlaufen.live.channel");
        System.clearProperty("winlaufen.live.secret");
    }

    @Test
    void systemConfigurationUsesTheFixedNetworkContractByDefault() {
        LiveServerConfig config = LiveServerConfig.system();

        assertEquals("0.0.0.0", config.httpBindAddress());
        assertEquals(44440, config.httpPort());
        assertEquals("0.0.0.0", config.webSocketBindAddress());
        assertEquals(44441, config.webSocketPort());
        assertEquals("local", config.channelId());
    }

    /** Windows: the scheduled task passes only the path; every value comes from the file. */
    @Test
    void readsAllValuesFromTheNamedFileWithoutASecretOnTheCommandLine(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("live-server.properties");
        // Windows PowerShell 5 writes UTF-8 with a byte-order mark.
        Files.writeString(file, "\uFEFF# Live Server\n"
                + "winlaufen.live.http.bind=127.0.0.1\n"
                + "winlaufen.live.http.port=45440\n"
                + "winlaufen.live.websocket.bind=127.0.0.2\n"
                + "winlaufen.live.websocket.port=45441\n"
                + "winlaufen.live.channel=wettkampf-a\n"
                + "winlaufen.live.secret=eigenes-geheimnis \n", StandardCharsets.UTF_8);

        LiveServerConfig config = LiveServerConfig.from(properties(
                LiveServerConfig.CONFIG_FILE_PROPERTY, file.toString()), Map.of());

        assertEquals("127.0.0.1", config.httpBindAddress());
        assertEquals(45440, config.httpPort());
        assertEquals("127.0.0.2", config.webSocketBindAddress());
        assertEquals(45441, config.webSocketPort());
        assertEquals("wettkampf-a", config.channelId());
        assertEquals("eigenes-geheimnis", config.ingestSecret());
    }

    /** Linux: systemd hands the secret over in the service environment, not as an argument. */
    @Test
    void takesTheSecretFromTheServiceEnvironment() {
        LiveServerConfig config = LiveServerConfig.from(new Properties(),
                Map.of(LiveServerConfig.SECRET_ENVIRONMENT_VARIABLE, "aus-der-umgebung"));

        assertEquals("aus-der-umgebung", config.ingestSecret());
    }

    @Test
    void anExplicitPropertyWinsOverFileAndEnvironment(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("live-server.properties");
        Files.writeString(file, "winlaufen.live.secret=aus-der-datei\nwinlaufen.live.http.port=45440\n");
        Properties system = properties(LiveServerConfig.CONFIG_FILE_PROPERTY, file.toString());
        system.setProperty("winlaufen.live.secret", "aus-dem-argument");

        LiveServerConfig config = LiveServerConfig.from(system,
                Map.of(LiveServerConfig.SECRET_ENVIRONMENT_VARIABLE, "aus-der-umgebung"));

        assertEquals("aus-dem-argument", config.ingestSecret());
        assertEquals(45440, config.httpPort());
    }

    @Test
    void theFileWinsOverTheEnvironment(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("live-server.properties");
        Files.writeString(file, "winlaufen.live.secret=aus-der-datei\n");

        LiveServerConfig config = LiveServerConfig.from(
                properties(LiveServerConfig.CONFIG_FILE_PROPERTY, file.toString()),
                Map.of(LiveServerConfig.SECRET_ENVIRONMENT_VARIABLE, "aus-der-umgebung"));

        assertEquals("aus-der-datei", config.ingestSecret());
    }

    /** A value means what it meant when the installer expanded it into an argument. */
    @Test
    void aBackslashInTheFileIsKeptLiterally(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("live-server.properties");
        Files.writeString(file, "winlaufen.live.secret=ab\\cd=ef#gh\n");

        LiveServerConfig config = LiveServerConfig.from(
                properties(LiveServerConfig.CONFIG_FILE_PROPERTY, file.toString()), Map.of());

        assertEquals("ab\\cd=ef#gh", config.ingestSecret());
    }

    /** Saved again in an editor's ANSI encoding, as Windows PowerShell read it before. */
    @Test
    void aFileWithoutUtf8IsReadAsWindows1252(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("live-server.properties");
        Files.write(file, "winlaufen.live.secret=Grüße-1234\n".getBytes("windows-1252"));

        LiveServerConfig config = LiveServerConfig.from(
                properties(LiveServerConfig.CONFIG_FILE_PROPERTY, file.toString()), Map.of());

        assertEquals("Grüße-1234", config.ingestSecret());
    }

    /** #34: without an explicit key there is none; bridges need an approval. */
    @Test
    void withoutAnySourceThereIsNoSecretAndNoFormerDefault() {
        LiveServerConfig config = LiveServerConfig.from(new Properties(), Map.of());

        assertNull(config.ingestSecret());
        assertFalse(config.namesFormerDefaultSecret());
    }

    @Test
    void anEmptySecretInTheEnvironmentMeansNone() {
        LiveServerConfig config = LiveServerConfig.from(new Properties(),
                Map.of(LiveServerConfig.SECRET_ENVIRONMENT_VARIABLE, ""));

        assertNull(config.ingestSecret());
    }

    @Test
    void readsTheApprovalFiles(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("live-server.properties");
        Files.writeString(file, "winlaufen.live.approvals=" + dir.resolve("bridges") + "\n"
                + "winlaufen.live.pending=" + dir.resolve("pending") + "\n");

        LiveServerConfig config = LiveServerConfig.from(
                properties(LiveServerConfig.CONFIG_FILE_PROPERTY, file.toString()), Map.of());

        assertEquals(dir.resolve("bridges"), config.approvalsFile());
        assertEquals(dir.resolve("pending"), config.pendingFile());
    }

    @Test
    void recognisesTheFormerDefaultSecretToReportIt() {
        LiveServerConfig config = LiveServerConfig.from(new Properties(),
                Map.of(LiveServerConfig.SECRET_ENVIRONMENT_VARIABLE, LiveServerConfig.DEFAULT_INGEST_SECRET));

        assertTrue(config.namesFormerDefaultSecret());
    }

    @Test
    void aNamedButMissingFileIsAnErrorRatherThanSilentDefaults(@TempDir Path dir) {
        Properties system = properties(LiveServerConfig.CONFIG_FILE_PROPERTY,
                dir.resolve("fehlt.properties").toString());

        assertThrows(IllegalArgumentException.class, () -> LiveServerConfig.from(system, Map.of()));
    }

    private static Properties properties(String key, String value) {
        Properties properties = new Properties();
        properties.setProperty(key, value);
        return properties;
    }
}
