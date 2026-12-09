package de.winlaufen.web.bridge.control;

import de.winlaufen.web.bridge.output.OutputConnectionState;
import de.winlaufen.web.contract.SourceHealth;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Product semantics of the Bridge Control surface.
 *
 * <p>The project has no JavaScript runtime available and must not add one, so the rules the
 * surface has to keep are pinned by source assertions that fail if they are weakened again. The
 * backend runtime values themselves are asserted as Java enums, so a translation can never be
 * mistaken for a protocol change.
 */
class BridgeControlUiContractTest {

    @Test
    void showsTheSpeakerWebProductNameAndTheSurfaceName() throws Exception {
        String html = resource("/bridge-control/index.html");

        assertTrue(html.contains("<title>Bridge Control · Sprecher-Web</title>"),
                "the browser tab names the surface and the product");
        assertTrue(html.contains("<strong>Sprecher-Web<span>Bridge Control</span></strong>"),
                "the header names the product and the surface");
        assertFalse(html.contains("WinLaufen Sprecher Web"), "the former product name is gone");
        assertFalse(html.contains("WinLaufen Web"), "the former ambiguous product name is gone");
    }

    @Test
    void showsTheMavenProjectVersionAndTheGitBuildIdInADiscreetFooter() throws Exception {
        String html = resource("/bridge-control/index.html");
        String css = resource("/bridge-control/control.css");
        String version = System.getProperty("product.version");
        // Without git metadata the plugin publishes nothing and the POM fallback applies.
        String buildId = System.getProperty("git.commit.id.describe", "unbekannt");

        assertNotNull(version, "the build passes the Maven project version to this test");
        assertTrue(html.contains("<footer class=\"version\"><span id=\"installed-version\" title=\"Build "
                        + buildId + "\">Sprecher-Web · Version " + version + "</span>"),
                "the status bar shows exactly the built version, the commit stays as diagnosis in the title");
        assertTrue(buildId.matches("unbekannt|[0-9a-f]{7,40}(-dirty)?"),
                "the build id stays an abbreviated commit id and never becomes a release tag");
        assertFalse(html.contains("${"), "no unresolved build placeholder reaches the browser");
        assertTrue(html.indexOf("<footer") > html.indexOf("</main>"),
                "the version stays below the content and never takes header space");
        assertTrue(css.contains("footer.version{"), "the footer keeps its own discreet rule");
    }

    @Test
    void keepsBackendRuntimeValuesUntouched() {
        assertEquals("DISCONNECTED,CONNECTED,STALE", names(SourceHealth.values()),
                "source health values are a protocol contract and must not be renamed");
        assertEquals("DISABLED,CONNECTING,CONNECTED,STALE,RETRY_WAIT,AWAITING_APPROVAL",
                names(OutputConnectionState.values()),
                "output states are a protocol contract and must not be renamed");
    }

    @Test
    void translatesEveryRuntimeValueForNormalUsers() throws Exception {
        String script = resource("/bridge-control/control.js");

        for (SourceHealth health : SourceHealth.values()) {
            assertTrue(script.contains(health.name() + ": '"),
                    "missing source translation for " + health);
        }
        for (OutputConnectionState state : OutputConnectionState.values()) {
            assertTrue(script.contains(state.name() + ": '"),
                    "missing target translation for " + state);
        }
        assertTrue(script.contains("CONNECTED: 'Daten aktuell'"));
        assertTrue(script.contains("DISCONNECTED: 'Keine Verbindung'"));
        assertTrue(script.contains("STALE: 'Keine aktuellen Daten'"));
        assertTrue(script.contains("CONNECTED: 'Verbunden'"), "targets keep their own words");
        assertTrue(script.contains("CONNECTING: 'Verbinde …'"));
        assertTrue(script.contains("RETRY_WAIT: 'Nicht erreichbar – neuer Versuch läuft'"));
        assertTrue(script.contains("STALE: 'Verbunden, aber keine Bestätigung'"));
        assertTrue(script.contains("DISABLED: 'Nicht in Verwendung'"));
        assertTrue(script.contains("|| state"), "an unknown state stays visible instead of vanishing");
    }

    @Test
    void hidesTheAckRevisionButKeepsTheLastError() throws Exception {
        String script = resource("/bridge-control/control.js");

        assertFalse(script.contains("ACK "), "the ACK revision is no longer part of the normal view");
        assertFalse(script.contains("lastAckedSourceRevision"),
                "the normal view no longer renders the acknowledged revision");
        assertTrue(script.contains("runtime.lastError"), "the last error stays visible as a hint");
    }

    @Test
    void explainsHowToEnableTheSpeakerInterfaceWhenTheSourceIsDisconnected() throws Exception {
        String html = resource("/bridge-control/index.html");
        String script = resource("/bridge-control/control.js");

        assertTrue(html.contains("Abwicklung → Sprecher-PC… → Verbinden"),
                "the help text names the exact WinLaufen menu path");
        assertTrue(html.contains("Abwicklungsfenster öffnen"),
                "WinLaufen sends its results from the Abwicklung window");
        assertTrue(html.contains("„PC-Zeit einblenden“"),
                "without PC time and without a timing device clock WinLaufen sends no clock (#115)");
        assertTrue(script.contains("status.sourceHealth === 'CONNECTED' && Boolean(status.clock)"),
                "the help text appears without a connection or without a competition time (#115)");
        assertTrue(script.contains("if (state === 'CONNECTED' && !clock) return 'Verbunden';"),
                "connected without a clock reads „Verbunden“, not „Daten aktuell“ (#115)");
    }

    @Test
    void asksWhereWinLaufenRunsInsteadOfShowingTechnicalSourceFields() throws Exception {
        String html = resource("/bridge-control/index.html");

        assertTrue(html.contains("Wo läuft WinLaufen?"), "the source section asks a plain question");
        assertTrue(html.contains("value=\"local\"> Auf diesem Computer"));
        assertTrue(html.contains("value=\"remote\"> Auf einem anderen Computer"));
        assertTrue(html.contains("Hostname oder IPv4-Adresse, z. B. WINLAUFEN-PC oder 192.168.95.20"),
                "the remote field explains what belongs in it");
        assertFalse(html.contains("WINLAUFEN\" disabled"),
                "the source system is not variable and is no longer shown as a field");
        assertTrue(html.contains("Sprecher-PC-Schnittstelle · TCP 4444"),
                "the fixed protocol port stays visible as information");
        assertFalse(html.contains("name=\"sourcePort\""), "the fixed port is never an input");
    }

    @Test
    void showsTheWinLaufenComputerFieldOnlyForAnotherComputer() throws Exception {
        String html = resource("/bridge-control/index.html");
        String css = resource("/bridge-control/control.css");
        String script = resource("/bridge-control/control.js");

        assertTrue(html.contains("<label id=\"source-host-field\" hidden>"),
                "the host block starts hidden and is only shown on demand");
        // Ohne diese Regel wuerde label{display:block} das hidden-Attribut aushebeln.
        assertTrue(collapse(css).contains("[hidden]{display:none!important}"),
                "an author rule must not defeat the hidden attribute");
        assertTrue(script.contains("hostField.hidden = !remote"),
                "the host block follows the choice");
        assertTrue(script.contains("hostInput.required = false"),
                "a hidden field never blocks the form with an invisible validation error");
    }

    @Test
    void keepsTheUnchangedSourceHostContract() throws Exception {
        String html = resource("/bridge-control/index.html");
        String script = resource("/bridge-control/control.js");

        assertTrue(html.contains("<input type=\"hidden\" name=\"sourceHost\" form=\"config\">"),
                "the POST still carries exactly sourceHost");
        assertEquals(1, occurrences(html, "name=\"sourceHost\""),
                "there is exactly one sourceHost field in the request");
        assertTrue(script.contains("body.delete('sourceLocation')"),
                "the radio group is a form helper and must not reach the API");
        assertTrue(script.contains("const LOCAL_SOURCE_HOST = '127.0.0.1'"));
    }

    @Test
    void adoptsAStoredHostVerbatimAndCanonicalisesOnlyOnAnExplicitChoice() throws Exception {
        String script = resource("/bridge-control/control.js");

        assertTrue(script.contains("form.sourceHost.value = host;"),
                "loading keeps the stored host byte for byte");
        assertTrue(script.contains("form.sourceHost.value = remote ? hostInput.value.trim() : LOCAL_SOURCE_HOST;"),
                "only a user choice replaces the host with the loopback address");
        assertTrue(script.contains("radio.onchange = sourceLocationChanged"),
                "canonicalisation is bound to the radio change, not to loading");
        assertTrue(script.contains("value === 'localhost'") && script.contains("/^127\\.\\d+\\.\\d+\\.\\d+$/"),
                "loopback detection covers localhost and the 127.0.0.0/8 range");
        assertTrue(script.contains("value === '::1'"), "IPv6 loopback counts as this computer");
    }

    @Test
    void explainsThatAHostIsNeitherAUrlNorRestrictedToIpv4() throws Exception {
        String script = resource("/bridge-control/control.js");

        assertTrue(script.contains("ohne http:// oder https://"),
                "a pasted URL is explained in the browser before the request is sent");
        assertTrue(script.contains("setCustomValidity"), "the hint uses standard form validation");
        assertFalse(script.contains("hostname only") || script.contains("nur IPv4"),
                "hostnames stay supported because the backend resolves them");
    }

    @Test
    void namesTheLocalViewAfterWhatTheUserOpensInTheBrowser() throws Exception {
        String html = resource("/bridge-control/index.html");
        String section = between(html, "<section id=\"browser-view\"", "</section>");

        assertTrue(section.contains("<h2 class=\"step-title\">Live-Ergebnisse weitergeben</h2>"),
                "the local view is named after what the user opens, not after the transport");
        assertTrue(html.contains("<section id=\"browser-view\" hidden>"),
                "without a built-in local target the section stays away");
        for (String technical : new String[]{"Ausgabeziel", "Output Target", "LOCAL", "Endpoint",
                "Channel", "Secret"}) {
            assertFalse(section.contains(technical),
                    "the local view must not expose the technical term " + technical);
        }
    }

    @Test
    void separatesTheLocalViewFromAdditionalLiveServers() throws Exception {
        String html = resource("/bridge-control/index.html");

        assertFalse(html.contains("Ausgabeziele"),
                "the internal fan-out term is gone from the surface");
        assertFalse(html.contains("Weiteres Ausgabeziel hinzufügen"), "the old button label is gone");
        assertTrue(html.contains("<h2>Weitere Übertragung</h2>"),
                "additional live servers get their own section");
        assertTrue(html.contains(">Weiteren Live-Server verbinden</button>"),
                "the button says what it does in the user's words");
        assertTrue(html.indexOf("browser-view") < html.indexOf("Weitere Übertragung"),
                "the local view comes before the optional additional transmission");
    }

    @Test
    void offersTheResultAddressesAsTheStepToPassThemOn() throws Exception {
        String html = resource("/bridge-control/index.html");
        String section = between(html, "<section id=\"browser-view\"", "</section>");

        // #126 put the addresses at the top; #133 makes passing them on the last step of the flow,
        // at the top of its own area, so on a wide screen they still stand in the first row.
        int share = html.indexOf("<div class=\"area\" id=\"area-share\">");
        assertTrue(share > 0 && html.indexOf("<section id=\"browser-view\"") > share
                && html.indexOf("<section id=\"browser-view\"") < html.indexOf("<section", share + 1) + 1,
                "#133: the addresses open the area for passing the results on");
        assertTrue(section.contains("Sprecher, Trainer, Sportler und Zuschauer"),
                "one sentence says that the same address serves everyone");
        assertTrue(section.contains("<ul id=\"result-addresses\""), "the addresses are a list");
        assertTrue(section.contains("<div id=\"local-targets\"></div>"),
                "the built-in target stays in the form, so the request keeps it");
    }

    @Test
    void takesTheAddressesFromTheBridgeInsteadOfTheAddressBar() throws Exception {
        String script = resource("/bridge-control/control.js");

        assertTrue(script.contains("showResultAddresses(status.resultAddresses);"),
                "the bridge determines the addresses, however the page was opened");
        assertFalse(script.contains("function lanHost") || between(script, "function resultAddressItem", "\n}\n")
                        .contains("location"),
                "the address bar of this page no longer decides which address is shown");
        assertTrue(script.contains("if (key === resultAddressesShown) return;"),
                "an unchanged list is not rebuilt every second");
        assertTrue(script.contains("link.target = '_blank'") && script.contains("link.rel = 'noopener'"),
                "an address opens in a new tab and Bridge Control stays open");
        assertTrue(script.contains("state.textContent = address.note;"),
                "an address that does not work right now says why, in the bridge's words");
        assertTrue(script.contains("if (address.scope === 'THIS_COMPUTER') return item;"),
                "no copy and no QR code for localhost: a notice with it would lead nowhere");
    }

    @Test
    void copiesShowsSavesAndPrintsTheQrCodeWithoutAnOnlineService() throws Exception {
        String html = resource("/bridge-control/index.html");
        String script = resource("/bridge-control/control.js");
        String css = resource("/bridge-control/control.css");

        assertTrue(script.contains("return `/api/v1/qr?url=${encodeURIComponent(url)}`;"),
                "the QR code comes from the bridge itself, the one implementation");
        assertFalse(html.contains("https://") || script.contains("https://api") || script.contains("cdn"),
                "no external resource and no online service");
        assertTrue(script.contains("navigator.clipboard && window.isSecureContext")
                        && script.contains("document.execCommand('copy')"),
                "copying works over localhost and from the network over plain http");
        assertTrue(script.contains("canvas.toBlob(resolve, 'image/png')") && script.contains("link.download"),
                "the QR code is saved as a picture file");
        assertTrue(script.contains("window.print()") && html.contains("<div id=\"print-sheet\">"),
                "a plain print sheet with address and QR code");
        assertTrue(collapse(css).contains("body>*{display:none!important}")
                        && collapse(css).contains("#print-sheet{display:block!important"),
                "the print shows only the sheet");
        assertTrue(html.contains("<dialog id=\"qr-dialog\""), "the QR code opens in a dialog");
    }

    @Test
    void theStatusBarOffersANewVersionButNeverCallsAnUnknownCheckCurrent() throws Exception {
        String html = resource("/bridge-control/index.html");
        String script = resource("/bridge-control/control.js");

        assertTrue(script.contains("showUpdate(status.update, status.platform);"),
                "#13: only the bridge asks for a newer version; the page shows its answer");
        assertTrue(script.contains("`Neue Version verfügbar: ${currentUpdate.latest}`"),
                "a newer version is named in the status bar");
        assertTrue(script.contains("state === 'FAILED' ? 'Ohne Internet keine Prüfung auf neue Versionen'"),
                "a check that was not possible names its cause instead of reading like a fault");
        assertTrue(script.contains(": state === 'CURRENT' ? 'aktuell'"),
                "only a successful check says up to date");
        assertFalse(script.contains("api.github.com"), "the browser asks nothing on the internet");
        assertTrue(html.contains(">Jetzt aktualisieren</button></footer>"), "the button sits in the status bar");
    }

    @Test
    void theUpdateDialogExplainsTheInterruptionAndWorksOnlyOnThisComputer() throws Exception {
        String html = resource("/bridge-control/index.html");
        String script = resource("/bridge-control/control.js");
        String dialog = between(html, "<dialog id=\"update-dialog\"", "</dialog>");

        assertTrue(dialog.contains("etwa eine Minute unterbrochen"));
        assertTrue(dialog.contains("Einstellungen, Passwort und Startliste bleiben erhalten"));
        assertTrue(dialog.contains("zuerst den Live Server aktualisieren"));
        assertTrue(dialog.contains("WinLaufen liefert gerade Daten"));
        assertTrue(collapse(dialog).contains("Die Ergebnisliste erscheint danach erst wieder mit der nächsten Zeitnahme."),
                "the same consequence as in the competition question of the setup");
        assertTrue(script.contains("currentSourceHealth !== 'CONNECTED'"),
                "the competition warning shows while WinLaufen delivers data");
        assertTrue(script.contains("Terminal und führen Sie '") && script.contains("'diesen Befehl aus;"),
                "the command comes with a whole sentence saying what to do and where");
        assertTrue(script.contains("return isLocalSourceHost(location.hostname);")
                        && script.contains("'Aktualisieren Sie am Rechner mit Sprecher-Web.'"),
                "from another device nothing is updated");
    }

    /** #166: the new competition says what it deletes and when to start it; a file is optional. */
    @Test
    void theNewCompetitionDialogNamesWhatIsDeletedAndWhenToStartIt() throws Exception {
        String html = resource("/bridge-control/index.html");
        String script = resource("/bridge-control/control.js");
        String section = between(html, "<section id=\"competition\">", "</section>");
        // #133, UI-Standard: a critical action is outlined red, ends with "…" and asks the second
        // step in the same tile, not in a window of its own.
        String dialog = collapse(between(html, "<div id=\"competition-confirm\" class=\"confirm\" hidden>",
                "<p id=\"competition-result\""));
        assertFalse(html.contains("<dialog id=\"competition-dialog\""), "no window of its own");
        assertTrue(section.contains("<div id=\"competition-confirm\""), "the second step sits in the tile");
        assertTrue(section.contains("id=\"competition-open\" class=\"danger\">Neuer Wettkampf …</button>"));
        assertTrue(dialog.contains("id=\"competition-start\" class=\"armed\""), "the confirmation is filled red");
        assertTrue(dialog.contains("Ergebnisse, aktueller Einlauf, WinLaufen-Nachricht und Startliste des bisherigen "
                + "Wettkampfs werden auf allen Live-Servern gelöscht."));
        assertTrue(dialog.contains("Einstellungen, Passwort und Verbindungen bleiben erhalten."));
        assertTrue(dialog.contains("Erst auslösen, wenn in WinLaufen der neue Wettkampf geöffnet ist."));
        assertTrue(dialog.contains("Startliste des neuen Wettkampfs (optional)"));
        assertTrue(dialog.contains("accept=\".wtk,.csv,.txt,.xlsx\""), "the same formats as the import");
        assertTrue(script.contains("fetch(`/api/v1/competition/new${query}`"));
        assertTrue(script.contains("'Content-Type': 'application/octet-stream'"));
        assertTrue(script.contains("count === 1 ? '1 Klasse' : `${count} Klassen`"), "singular and plural");
        assertTrue(script.contains("Der bisherige Wettkampf `")
                && script.contains("'und die Startliste bleiben unverändert.'"));
    }

    @Test
    void underWindowsTheDialogStartsTheExistingCommandAfterARequestOnThisComputer() throws Exception {
        String html = resource("/bridge-control/index.html");
        String script = resource("/bridge-control/control.js");

        assertTrue(between(html, "<dialog id=\"update-dialog\"", "</dialog>")
                .contains(">Aktualisierung starten</button>"), "the confirmation in the dialog");
        assertTrue(script.contains("const UPGRADE_LINK = 'winlaufen-web-upgrade:';")
                        && script.contains("location.href = UPGRADE_LINK;"),
                "#13, Weg B: a fixed address; nothing from the page is appended to it");
        String start = between(script, "async function startUpdate()", "\n}\n");
        assertTrue(start.indexOf("'/api/v1/update/request'") < start.indexOf("location.href = UPGRADE_LINK"),
                "first the request at the bridge, then the command");
        assertTrue(start.contains("updateMessage(`Nicht gestartet: ${error.message}`);\n    start.disabled = false;\n"
                + "    return;"), "a refused request opens nothing");
        String how = between(script, "function showUpdateHow()", "\n}\n");
        assertTrue(how.indexOf("start.hidden = true;") < how.indexOf("!onThisComputer()")
                        && how.indexOf("!onThisComputer()") < how.indexOf("currentPlatform === 'windows'")
                        && how.indexOf("currentPlatform === 'windows'") < how.indexOf("start.hidden = false;")
                        && how.indexOf("start.hidden = false;") < how.indexOf("currentPlatform === 'linux'"),
                "the start button only under Windows and only at this computer; Linux keeps the command");
        assertTrue(how.contains("„Diese Website versucht, Sprecher-Web zu öffnen.“ Wählen Sie „Öffnen“."),
                "the dialog says beforehand what the browser will ask, in its own words");
        assertTrue(script.contains("followUpdateRun(status.update);") && script.contains("followUpdateRun(null);")
                        && script.contains("'Nicht aktualisiert, Hinweis im Fenster am Rechner'"),
                "the result comes from the status alone: gone, back with a new version, or not updated");
    }

    @Test
    void keepsTheStoredTargetOrderAcrossTheTwoSections() throws Exception {
        String script = resource("/bridge-control/control.js");

        assertTrue(script.contains("node.dataset.order = order"),
                "every target remembers its position in the stored configuration");
        assertTrue(script.contains("[...localTargets.children, ...targets.children]")
                        && script.contains("Number(left.dataset.order) - Number(right.dataset.order)"),
                "serialisation restores the original order, so outputs.N indices stay stable");
        assertTrue(script.contains("const nodes = targetNodes();"),
                "the request is built from both sections");
    }

    @Test
    void keepsTheBuiltInLocalTargetFreeOfEditableFields() throws Exception {
        String html = resource("/bridge-control/index.html");
        String localTemplate = between(html, "<template id=\"local-target-template\">", "</template>");

        for (String field : new String[]{"id", "type", "enabled", "endpoint", "channelId", "secret"}) {
            assertTrue(localTemplate.contains("<input type=\"hidden\" data-name=\"" + field + "\">"),
                    field + " travels with the request but is not shown");
        }
        assertEquals(6, occurrences(localTemplate, "<input "),
                "the built-in target has no input other than the six hidden ones");
        assertEquals(6, occurrences(localTemplate, "type=\"hidden\""),
                "no field of the built-in target is editable");
        assertFalse(localTemplate.contains("class=\"remove\""),
                "the built-in target cannot be removed in the normal view");
        assertFalse(localTemplate.contains("type=\"checkbox\""),
                "the built-in target cannot be switched off by accident");
    }

    @Test
    void detectsTheBuiltInLocalTargetConservatively() throws Exception {
        String script = resource("/bridge-control/control.js");
        String detection = collapse(between(script, "function isBuiltInLocalTarget", "\n}\n"));

        assertTrue(detection.contains("value.type !== 'LOCAL'"), "type LOCAL is required");
        assertTrue(detection.contains("new URL(value.endpoint).hostname"),
                "the endpoint host decides, not the freely chosen id");
        assertTrue(detection.contains("return isLocalSourceHost(host)"),
                "only a loopback endpoint counts as the built-in target");
        assertTrue(detection.contains("} catch (error) { return false; }"),
                "an unparsable endpoint falls back to the technical rendering");
        assertFalse(script.contains("value.id === 'local'"),
                "the id is not reserved and must not decide this");
    }

    @Test
    void keepsEveryHiddenValueOfTheBuiltInTargetInTheRequest() throws Exception {
        String script = resource("/bridge-control/control.js");

        assertTrue(script.contains("field('id').value = value.id;"), "the stored id is kept as is");
        assertTrue(script.contains("field('endpoint').value = value.endpoint;"),
                "the stored endpoint is kept byte for byte and never recomputed");
        assertTrue(script.contains("field('channelId').value = value.channelId;"),
                "the stored channel is kept as is");
        assertTrue(script.contains("field('enabled').value = value.enabled ? 'on' : '';"),
                "the stored enabled flag is carried over instead of being forced on");
        assertTrue(script.contains("field('secret').value = '';"),
                "an empty secret keeps the stored one, exactly as before");
        assertTrue(script.contains("body.set(`target.${index}.${input.dataset.name}`"),
                "the serialisation still walks every data-name field of every target");
        assertFalse(script.contains("crypto.randomUUID") || script.contains("Math.random"),
                "no new identifier is generated for an existing target");
    }

    @Test
    void leavesForeignTargetsFullyEditable() throws Exception {
        String html = resource("/bridge-control/index.html");
        String technical = between(html, "<template id=\"target-template\">", "</template>");

        assertTrue(technical.contains("<option>SELFHOST</option>"));
        assertTrue(technical.contains("<option>RICHTER_PROJECTS</option>"));
        for (String field : new String[]{"id", "endpoint", "channelId", "secret"}) {
            assertTrue(technical.contains("data-name=\"" + field + "\""),
                    field + " stays editable for a foreign target");
        }
        assertTrue(technical.contains("type=\"checkbox\" data-name=\"enabled\""),
                "a foreign target can still be switched off");
        assertTrue(technical.contains("class=\"remove\""), "a foreign target can still be removed");
    }

    @Test
    void asksOnlyForTheAddressWhenConnectingAnotherLiveServer() throws Exception {
        String html = resource("/bridge-control/index.html");
        String technical = between(html, "<template id=\"target-template\">", "</template>");
        String visible = technical.substring(0, technical.indexOf("<details"));

        assertTrue(visible.contains("<label>IP-Adresse des Live-Servers<input data-role=\"address\""),
                "the normal case asks for the address in the user's words");
        assertTrue(visible.contains("required"), "the address is the one field that must be filled");
        assertEquals(2, occurrences(visible, "<input "),
                "outside the advanced block there is only the address and the enabled switch");
        assertTrue(visible.contains("type=\"checkbox\" data-name=\"enabled\""),
                "a target can still be switched off without opening the technical values");
        assertFalse(visible.contains("data-name=\"address\""),
                "the address is a form helper and must never enter the POST contract");
    }

    @Test
    void keepsEveryTechnicalValueUnderAdvancedSettings() throws Exception {
        String html = resource("/bridge-control/index.html");
        String advanced = between(html, "<details data-role=\"advanced\">", "</details>");

        assertTrue(advanced.contains("<summary>Erweiterte Einstellungen</summary>"));
        for (String field : new String[]{"id", "type", "endpoint", "channelId", "secret"}) {
            assertTrue(advanced.contains("data-name=\"" + field + "\""),
                    field + " stays visible and editable for an unusual configuration");
        }
        assertTrue(advanced.contains("<option>SELFHOST</option>")
                        && advanced.contains("<option>RICHTER_PROJECTS</option>"),
                "the target type stays a deliberate choice");
        assertTrue(advanced.contains("Neuer Verbindungsschlüssel (leer = beibehalten)"),
                "the surface says Verbindungsschlüssel, the configuration keeps calling it secret");
        assertFalse(advanced.contains(">Secret<"), "the technical term stays out of the label");
    }

    @Test
    void derivesTheIngestEndpointFromTheAddressOnTheFixedPort() throws Exception {
        String script = resource("/bridge-control/control.js");

        assertTrue(script.contains("const INGEST_PATH_PREFIX = '/bridge/v1/channels/'"),
                "the ingest path is the contract value, not a guess");
        assertTrue(script.contains("const DEFAULT_CHANNEL = 'local'"),
                "the simple case uses the channel the live server serves by default");
        assertTrue(script.contains(
                        "return `ws://${address}:${LIVE_WEBSOCKET_PORT}${INGEST_PATH_PREFIX}${channel}`;"),
                "an IPv4 address yields the plaintext ingest endpoint on port 44441");
        assertTrue(script.contains(
                        "return `ws://[${address}]:${LIVE_WEBSOCKET_PORT}${INGEST_PATH_PREFIX}${channel}`;"),
                "an IPv6 literal is bracketed instead of producing an invalid URL");
        assertTrue(script.contains("return `wss://${address}${INGEST_PATH_PREFIX}${channel}`;"),
                "a hostname has no default ingest port and is connected encrypted");
        assertTrue(script.contains("addTarget({type: 'SELFHOST', channelId: DEFAULT_CHANNEL, enabled: true})"),
                "a new live server starts as an enabled SELFHOST target on the default channel");
    }

    @Test
    void derivesTheTargetIdDeterministicallyFromAddressAndChannel() throws Exception {
        String script = resource("/bridge-control/control.js");

        assertTrue(script.contains("return `selfhost-${slug(address)}-${slug(channel)}`"),
                "the channel belongs in the id so one server can hold several events later");
        assertTrue(script.contains("for (let suffix = 2; suffix <= 99; suffix++)"),
                "a collision is resolved by a readable counter");
        assertFalse(script.contains("crypto.randomUUID") || script.contains("Math.random"),
                "the id stays reproducible, so a stored connection key survives re-entry");
        assertTrue(script.contains("matchesDerivedId"),
                "a stored id with a collision counter is still recognised as derived");
    }

    @Test
    void rendersTheBackendWarningsInsteadOfDecidingThemInJavaScript() throws Exception {
        String html = resource("/bridge-control/index.html");
        String script = resource("/bridge-control/control.js");

        assertTrue(html.contains("data-role=\"transportWarning\" hidden")
                        && html.contains("<p class=\"hint\" data-role=\"keyId\" hidden></p>"),
                "the warning and the key id have their own permanent place and start empty");
        assertTrue(script.contains("warning.textContent = value.transportWarning || '';")
                        && script.contains("`Kennung für die Freigabe am Live Server: ${value.keyId}`"),
                "the surface shows exactly the texts the API delivers");
        assertFalse(script.contains("Unverschlüsselte Verbindung")
                        || script.contains("Standard-Verbindungsschlüssel"),
                "no warning text is duplicated in the browser, so no second policy can drift");
        assertTrue(script.contains("warning.hidden = !value.transportWarning;"),
                "a target without a warning shows none");
        assertTrue(script.contains("AWAITING_APPROVAL: 'Wartet auf Freigabe am Live Server'"));
    }

    @Test
    void explainsAPastedUrlOrAnAppendedPortBeforeTheRequestIsSent() throws Exception {
        String script = resource("/bridge-control/control.js");

        assertTrue(script.contains("Bitte nur die Adresse eintragen, ohne http:// und ohne Pfad")
                        && script.contains("Bitte nur die IP-Adresse eintragen, ohne Port"),
                "the two common typing mistakes are explained in the user's words");
        assertTrue(script.contains("address.setCustomValidity(addressProblem(address.value.trim()));"),
                "the hint uses standard form validation, like the WinLaufen host field");
        assertTrue(script.contains("if (address.validity.valid) deriveFromAddress(node);"),
                "an unusable address never produces a derived endpoint");
    }

    @Test
    void neverRecalculatesAConfigurationTheUserMaintainsByHand() throws Exception {
        String script = resource("/bridge-control/control.js");

        assertTrue(script.contains("if (node.dataset.manual === 'true') return;"),
                "a manual target is never overwritten by the derivation");
        assertTrue(script.contains("targetField(node, 'id').oninput = () => setManualTarget(node);")
                        && script.contains("targetField(node, 'endpoint').oninput = () => setManualTarget(node);"),
                "editing id or endpoint switches the target to manual maintenance");
        assertTrue(script.contains("if (!endpoint && !id) return true;"),
                "a target that was just added counts as derived and starts simple");
        assertTrue(script.contains("address.disabled = true;"),
                "a hidden or stale address must not block the form as a required field");
        assertTrue(script.contains("if (event.target.closest('[data-role=advanced]')) advanced(node).open = true;"),
                "an invalid field inside the collapsed block opens it instead of blocking silently");
    }

    @Test
    void savesOutputsIndependentlyAndDistinguishesUnsavedTargets() throws Exception {
        String html = resource("/bridge-control/index.html");
        String script = resource("/bridge-control/control.js");
        assertTrue(html.contains("id=\"save-outputs\" form=\"config\" formnovalidate"));
        assertTrue(script.contains("input.reportValidity()"));
        assertTrue(script.contains("const scope = submitter?.dataset.scope || 'all';"));
        assertTrue(script.contains("body.set('scope', scope);"));
        assertTrue(script.contains("node.dataset.saved === 'false'"));
        assertTrue(script.contains("Nicht gespeichert"));
        assertTrue(script.contains("Gespeichert · Noch kein Status"));
        assertTrue(script.contains("Quelländerung ist nicht gespeichert"));
        assertTrue(script.contains("savedSourceHost === ''"));
        assertTrue(script.contains("die bisherige Quelle bleibt aktiv"));
        assertTrue(script.contains("Gespeichert; Aktualisieren der Anzeige fehlgeschlagen"));
        assertTrue(script.contains("persisted = true;"));
        assertTrue(script.contains("showConfig(savedConfig, scope)"));
        assertTrue(script.contains("addTarget(value, true)"));
    }

    private static String between(String value, String start, String end) {
        int from = value.indexOf(start);
        assertTrue(from >= 0, "missing " + start);
        int to = value.indexOf(end, from);
        assertTrue(to > from, "missing " + end + " after " + start);
        return value.substring(from, to);
    }

    private static int occurrences(String value, String needle) {
        return (value.length() - value.replace(needle, "").length()) / needle.length();
    }

    private static String names(Enum<?>[] values) {
        StringBuilder builder = new StringBuilder();
        for (Enum<?> value : values) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(value.name());
        }
        return builder.toString();
    }

    @Test
    void offersTheStartListImportForTheSupportedExportFormats() throws Exception {
        String html = resource("/bridge-control/index.html");

        assertTrue(html.contains("<h2 class=\"step-title\">Startliste oder Wettkampfdatei importieren</h2>"), "the surface has a start list section");
        assertTrue(html.contains("accept=\".wtk,.csv,.txt,.xlsx\""),
                "the file dialog offers the competition file and exactly the supported export formats");
        assertFalse(html.contains(".xls\""), "the old binary format is never offered");
        String hint = collapse(between(html, "<section id=\"startlist\">", "</section>"));
        assertTrue(hint.contains("Jeder Import ersetzt die bisherige Startliste vollständig."),
                "the surface says that an import replaces the whole start list");
        assertTrue(hint.contains("Ausschreibungsdaten der zuletzt importierten Wettkampfdatei bleiben"),
                "the surface says which data survive the import of an export (#158)");
        assertTrue(hint.contains("Vor einem Export in WinLaufen die Startliste einmal anzeigen"),
                "the surface names the pursuit pitfall of the export (#158)");
    }

    /**
     * The file input must stay outside the configuration form. Inside it, {@code FormData} would
     * drag the chosen file into the configuration POST, which knows nothing about start lists.
     */
    @Test
    void keepsTheStartListImportOutOfTheConfigurationForm() throws Exception {
        String html = resource("/bridge-control/index.html");

        String configForm = between(html, "<form id=\"config\"", "</form>");
        assertFalse(configForm.contains("id=\"startlist\""),
                "the start list section stands outside the configuration form, not inside it");
        assertFalse(configForm.contains("type=\"file\""), "no file input belongs to the configuration form");
        assertFalse(collapse(html).contains("type=\"file\" name="),
                "the file input carries no form field name");
    }

    @Test
    void uploadsTheStartListWithoutOfferingItToAnyForeignPage() throws Exception {
        String script = resource("/bridge-control/control.js");

        assertTrue(script.contains("/api/v1/startlist?name="), "the upload names its endpoint");
        assertTrue(script.contains("encodeURIComponent(file.name)"),
                "the file name is encoded before it becomes a query value");
        assertTrue(script.contains("'Content-Type': 'application/octet-stream'"),
                "the upload uses a content type a cross-origin post cannot set without a preflight");
    }

    @Test
    void showsTheLoadedStartListAndSaysWhenThereIsNone() throws Exception {
        String script = resource("/bridge-control/control.js");

        assertTrue(script.contains("Keine Startliste importiert"),
                "the empty state is named instead of showing zero participants");
        assertTrue(script.contains("!startList.generation"),
                "generation 0 decides the empty state, not the participant count");
        // #133: one line with file, source, participants and classes; the generation stays as a
        // diagnostic in the title.
        for (String part : new String[] {"startList.sourceLabel,", "SOURCE_NAMES[startList.source]",
                "`${startList.entryCount} Teilnehmer`", "classesText(startList.classCount)"}) {
            assertTrue(script.contains(part), "missing summary part " + part);
        }
        assertTrue(script.contains("status.title = `Generation ${startList.generation}`"));
        assertTrue(script.contains("status.textContent = parts.join(' · ');"),
                "server values are written as text, never as markup");
        assertFalse(script.contains("innerHTML"), "the surface never assembles markup from data");
    }

    @Test
    void reportsTheImportResultAndTheReasonForAFailure() throws Exception {
        String script = resource("/bridge-control/control.js");

        assertTrue(script.contains("Startliste erfolgreich importiert:"),
                "a successful import is confirmed");
        assertTrue(script.contains("Import fehlgeschlagen: ${error.message}"),
                "a failure shows the reason the bridge gave");
    }

    /** Collapses whitespace runs so an assertion describes structure, not indentation. */
    private static String collapse(String value) {
        return value.replaceAll("\\s+", " ");
    }

    /**
     * Git checks these resources out with the line endings of the running platform, so the
     * assertions must never depend on them.
     */
    /** #28: a stopped bridge or a broken network must not leave the last state standing. */
    @Test
    void reportsALostBridgeInsteadOfKeepingTheLastState() throws Exception {
        String html = resource("/bridge-control/index.html");
        String script = resource("/bridge-control/control.js");

        assertTrue(html.contains("<p id=\"control-link\" class=\"warn\" role=\"alert\" hidden></p>"),
                "a notice that is hidden while the bridge answers");
        assertTrue(script.contains("const STATUS_FAILURES_BEFORE_NOTICE = 3;"),
                "a single dropped poll stays quiet");
        assertTrue(script.contains("`Keine Verbindung zur Bridge seit ${timeOfDay(lastStatusAt)}`"),
                "the notice names the time of the last successful poll");
        assertTrue(script.contains("const UNKNOWN_TEXT = 'Unbekannt – Bridge nicht erreichbar';"));
        assertTrue(script.contains("node.textContent = UNKNOWN_TEXT;"),
                "source and header state become unknown, not the last value");
        assertTrue(script.contains("output.textContent = UNKNOWN_TEXT;"),
                "saved targets become unknown as well");
        assertTrue(script.contains("setTimeout(() => abort.abort(), STATUS_TIMEOUT_MS)"),
                "a poll that hangs on a broken network counts as a failure");
        assertTrue(script.contains("showBridgeReachable();\n    showStatus(status);"),
                "the next successful poll clears the notice");
        assertFalse(script.contains("setInterval(() => fetch('/api/v1/status')"),
                "no overlapping polls that never fail");
        assertFalse(script.contains(".catch(() => {})"), "no poll failure is swallowed silently");
    }

    /** #22: one discreet line under the source state, and the time of the last ACK per target. */
    @Test
    void showsWhyTheSourceIsInItsStateAndWhenATargetLastConfirmed() throws Exception {
        String html = resource("/bridge-control/index.html");
        String script = resource("/bridge-control/control.js");

        assertTrue(html.contains("<p id=\"source-diagnostics\" class=\"hint\" hidden></p>"));
        assertTrue(html.contains("<p id=\"source-rejected\" class=\"warn\" hidden></p>"));
        assertTrue(script.contains("showSourceDiagnostics(status.sourceDiagnostics, status.sourceHealth);"));
        assertTrue(script.contains("parts.push(`letzte Daten ${ageText(value.lastDataAt)}`);"));
        assertTrue(script.contains("parts.push(`Wiederverbindungen: ${value.reconnects}`);"));
        assertTrue(script.contains("`Ungültige Daten in der letzten Minute: ${value.rejectedLastMinute}`"),
                "discarded data is a hint of its own and never changes the state text");
        assertTrue(script.contains("` · letzte Bestätigung ${ageText(runtime.lastAckAt)}`"));
    }

    /** #12: each section says briefly what saving does (decision of 02.11.2026). */
    @Test
    void eachSectionNamesTheEffectOfSaving() throws Exception {
        String html = resource("/bridge-control/index.html");
        assertTrue(html.contains("Eine geänderte Adresse verbindet beim Speichern neu mit WinLaufen."));
        assertTrue(html.contains("Speichern verbindet nur geänderte Ziele neu; die übrigen bleiben verbunden."));
        assertTrue(html.contains("Wirkt nach dem Speichern sofort in allen Browsern."));
    }

    /** #27: tokens copied unchanged, no colour value of its own, one switch for light and dark. */
    @Test
    void followsTheUiStandardOfTheProductFamily() throws Exception {
        assertEquals(UI_TOKENS_SHA256, sha256(resource("/bridge-control/ui-tokens.css")),
                "ui-tokens.css is copied unchanged; a new version replaces file and checksum together");
        String html = resource("/bridge-control/index.html");
        String css = resource("/bridge-control/control.css");
        String script = resource("/bridge-control/control.js");

        assertTrue(html.contains("<html lang=\"de\" data-mode=\"light\" data-density=\"comfortable\">"),
                "light is the default of a setup page");
        assertTrue(html.indexOf("/assets/ui-tokens.css") < html.indexOf("/assets/control.css"));
        assertTrue(html.contains("localStorage.getItem('rp-mode')"), "the stored mode applies before the first paint");
        assertTrue(html.contains("<button type=\"button\" id=\"mode-toggle\" class=\"mode-toggle\">Dunkel</button>"));
        assertTrue(script.contains("try { localStorage.setItem('rp-mode', next); } catch (e) {}"));
        assertTrue(script.contains("=== 'dark' ? 'Hell' : 'Dunkel'"), "the button names the target mode");
        assertFalse(java.util.regex.Pattern.compile(":[^;{}]*(#[0-9a-fA-F]{3,8}\\b|rgb\\(|hsl\\()").matcher(css).find(),
                "no colour value outside ui-tokens.css");
        assertFalse(css.contains("prefers-color-scheme"), "the operator decides, not the operating system");
        assertTrue(css.contains("#health.ok,#source-status.ok{color:var(--ink)}"),
                "green is a dot, never the text of the normal source state");
    }

    /**
     * #133: the page follows the work as the operator sees it. Seven steps are numbered in order, each
     * with one sentence on why the operator does it; a hidden step (the heat release without heats)
     * does not count. What is needed only now and then stands apart. The version stands once, in the
     * status bar. Every section saves on its own and says when something is not saved yet.
     */
    @Test
    void followsTheWorkInNumberedStepsAndSavesEachSectionOnItsOwn() throws Exception {
        String html = resource("/bridge-control/index.html");
        String css = collapse(resource("/bridge-control/control.css"));
        String script = resource("/bridge-control/control.js");

        String[] steps = {"WinLaufen verbinden", "Neuer Wettkampf", "Startliste oder Wettkampfdatei importieren",
                "Startzeiten der Heats freigeben", "Veranstaltung prüfen", "Darstellung prüfen",
                "Live-Ergebnisse weitergeben"};
        assertEquals(steps.length, occurrences(html, "<h2 class=\"step-title\">"), "seven numbered steps");
        int previous = 0;
        for (String step : steps) {
            int at = html.indexOf("<h2 class=\"step-title\">" + step + "</h2>");
            assertTrue(at > previous, "step " + step + " in order");
            assertTrue(html.indexOf("<p class=\"why\">", at) < html.indexOf("</section>", at),
                    "step " + step + " says why the operator does it");
            previous = at;
        }
        assertTrue(html.indexOf("<p class=\"area-title\">Bei Bedarf</p>") > previous,
                "what is needed only now and then comes after the steps");
        assertTrue(css.contains("main{counter-reset:step}")
                && css.contains(".step-title::before{counter-increment:step;content:counter(step);"),
                "the numbers count only the visible steps");
        assertTrue(css.contains("header{position:sticky;top:0;"), "the header stays visible");
        assertFalse(html.contains("header-version"), "the version stands once, in the status bar");
        assertTrue(css.contains("main{max-width:2000px;"), "wide screens are used, not left empty");
        assertTrue(css.contains("grid-template-columns:repeat(auto-fit,minmax(min(100%,400px),1fr))"),
                "the areas stand side by side where there is room, fewer otherwise");

        for (String scope : new String[]{"source", "outputs", "presentation", "event"}) {
            assertEquals(1, occurrences(html, "data-scope=\"" + scope + "\""), "one save for " + scope);
        }
        assertEquals(4, occurrences(html, "formnovalidate data-scope="),
                "every save checks only its own fields");
        assertTrue(html.contains("<form id=\"config\"></form>"),
                "the fields join the form through form=\"config\", wherever their step stands");
        assertTrue(script.contains("note.textContent = 'Nicht gespeichert';"),
                "a changed section says that it is not saved yet");
        assertTrue(script.contains("`Jetzt über der Ergebnisanzeige: ${values.join(' · ')}`"),
                "the event step shows what the display shows now, without fetching anything");
        assertTrue(html.contains("id=\"event-from-file\" class=\"neutral\" hidden>Eigene Einträge entfernen</button>"),
                "the button says that it removes the operator's own entries");
        assertTrue(between(html, "<section id=\"password\">", "</section>").contains("<div id=\"maintenance\""),
                "update and password hints sit under maintenance");
        assertTrue(html.contains("<details id=\"password-settings\">"), "the rarely used password change folds");
    }

    /**
     * #229: every open page follows the stored state of the bridge. A section without own input
     * takes over what was saved elsewhere; with own input it keeps it and says so, and only a
     * second save replaces the newer state. The same for the heat release.
     */
    @Test
    void everyOpenPageFollowsTheStoredStateWithoutOverwritingNewerValues() throws Exception {
        String script = resource("/bridge-control/control.js");

        assertTrue(script.contains("followConfig(status.configRevisions);"), "the status names a section saved elsewhere");
        assertFalse(script.contains("followOperatorEvent"), "no second way for the event entries");
        assertTrue(script.contains("const clean = changed.filter(scope => !unsaved.has(scope));"),
                "only sections without own input take the stored state over");
        assertTrue(script.contains("changed.filter(scope => unsaved.has(scope)).forEach(scope => showSavedElsewhere(scope, revisions[scope]));"),
                "a section with own input keeps it and says that it was saved elsewhere");
        assertTrue(script.contains("'Inzwischen an anderer Stelle gespeichert. „Speichern“ ersetzt das durch Ihre Eingaben. '"));
        assertTrue(script.contains("if (shownRevisions[scope]) body.set('revision', shownRevisions[scope]);"),
                "a save names the state it was made on");
        assertTrue(script.contains("if (response.status === 409) {\n      showSavedElsewhere(scope,"),
                "a save refused by the bridge keeps the input and offers a second, deliberate save");
        assertTrue(script.contains("node.remove(); markScopeUnsaved('outputs');"), "removing a target is an unsaved change too");
        assertTrue(script.contains("body.set('importedAt', releaseShown.importedAt);")
                && script.contains("body.set('manual', releaseShown.manual.join(','));"),
                "the heat release names the start list and the release it was chosen on");
        assertTrue(script.contains("if (open && !automatic && open.has(box.value)) box.checked = open.get(box.value);"),
                "an open choice of heats survives a status that releases a heat by results");
        assertTrue(script.contains("'Neue Startliste: Die offene Auswahl galt der vorigen und ist verworfen.'"),
                "a new start list discards an open choice audibly");
    }

    /** #38: the import result says how the file was read. */
    @Test
    void theImportResultNamesTheEncoding() throws Exception {
        assertTrue(resource("/bridge-control/control.js")
                .contains("(result.encoding ? `, gelesen als ${result.encoding}` : '')"));
    }

    /** #24: the time in the header says where it comes from. */
    @Test
    void labelsTheCompetitionTime() throws Exception {
        String html = resource("/bridge-control/index.html");
        assertTrue(html.contains("title=\"Wettkampfzeit aus WinLaufen, keine Uhr dieses Geräts\"><small>Wettkampfzeit (WinLaufen)</small><b id=\"clock\">"));
    }

    static final String UI_TOKENS_SHA256 = "3e998edb97ebc0d7e38ebbe663a64c602c4d8eb1eacf2e4c432eb50c68d4159c";

    private static String sha256(String text) throws Exception {
        return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    private static String resource(String name) throws Exception {
        try (var input = BridgeControlUiContractTest.class.getResourceAsStream(name)) {
            assertNotNull(input, "missing resource " + name);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("\r\n", "\n")
                    .replace("\r", "\n");
        }
    }
}
