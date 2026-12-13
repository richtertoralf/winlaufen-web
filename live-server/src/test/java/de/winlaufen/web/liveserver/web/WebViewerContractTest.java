package de.winlaufen.web.liveserver.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.winlaufen.web.contract.CanonicalState;
import de.winlaufen.web.contract.ClassSnapshot;
import de.winlaufen.web.contract.Competition;
import de.winlaufen.web.contract.CompetitionClass;
import de.winlaufen.web.contract.CurrentFinish;
import de.winlaufen.web.contract.PresentationConfig;
import de.winlaufen.web.contract.SourceHealth;
import de.winlaufen.web.liveserver.state.ClockMeasurement;
import de.winlaufen.web.liveserver.state.PublishedState;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Product semantics of the web viewer.
 *
 * <p>The column projection and the LIVE class rule are asserted as behaviour against the real
 * published JSON. The project has no JavaScript runtime available and must not add one, so the
 * viewer's own implementation of these two rules is additionally pinned by source assertions that
 * fail if the rule is weakened again.
 */
class WebViewerContractTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final List<String> BIATHLON_HEADERS = List.of(
            "Rang", "StNr", "Name, Vorname", "Verein", "Vbd", "Nation", "Schießen",
            "Gesamtzeit", "Rückstand");
    private static final List<String> BIATHLON_ROW = List.of(
            "1", "101", "Name", "Club", "Vbd-Wert", "DE", "1 0 2 0 ", "3:30:35.1", "0:00:00.0");

    @Test
    void exactPublicColumnOptionsKeepHeadersAndCellsIndexAligned() {
        assertProjection(new PresentationConfig(true, true, true, true, false),
                BIATHLON_HEADERS, BIATHLON_ROW);
        assertProjection(new PresentationConfig(false, true, true, true, false),
                without("Verein"), withoutCell(3));
        assertProjection(new PresentationConfig(true, false, true, true, false),
                without("Vbd"), withoutCell(4));
        assertProjection(new PresentationConfig(true, true, false, true, false),
                without("Nation"), withoutCell(5));
        assertProjection(new PresentationConfig(true, true, true, false, false),
                without("Schießen"), withoutCell(6));
        assertProjection(new PresentationConfig(false, false, false, false, false),
                List.of("Rang", "StNr", "Name, Vorname", "Gesamtzeit", "Rückstand"),
                List.of("1", "101", "Name", "3:30:35.1", "0:00:00.0"));
    }

    @Test
    void liveViewFollowsTheClassOfTheNewestResultSnapshot() throws Exception {
        // Class 0 reports first, then class 1. LIVE must move to class 1.
        JsonNode first = MAPPER.readTree(PublicJson.state(published(1, 0)));
        assertEquals(0, first.get("state").get("currentFinish").get("classIndex").asInt());
        assertEquals(0, liveClassIndex(null, first));

        JsonNode second = MAPPER.readTree(PublicJson.state(published(2, 1)));
        assertEquals(1, second.get("state").get("currentFinish").get("classIndex").asInt());
        assertEquals(1, liveClassIndex(0, second),
                "LIVE must follow the class of the newest result snapshot");

        // And back again, which the pinned-once implementation could never do.
        JsonNode third = MAPPER.readTree(PublicJson.state(published(3, 0)));
        assertEquals(0, liveClassIndex(1, third));
    }

    @Test
    void viewerAppliesTheLiveClassRuleUnconditionally() throws Exception {
        String script = resource("/web-viewer/viewer.js");
        assertTrue(script.contains("if (state.currentFinish) liveClassIndex = state.currentFinish.classIndex;"),
                "LIVE must adopt the transmitted class on every snapshot");
        assertFalse(script.contains("liveClassIndex === null"),
                "the class must not be pinned to the first snapshot ever received");
    }

    @Test
    void rebuildsTheClassPickerOnlyWhenTheOfferedClassesChanged() throws Exception {
        String script = resource("/web-viewer/viewer.js");

        // Ein Uhrtelegramm erzeugt sekuendlich einen Snapshot. Baut die Ergebnisansicht dabei
        // ihre Klassenauswahl neu auf, zerstoert das eine offene mobile Auswahl.
        assertTrue(script.contains("JSON.stringify(classes.map(item => [item.index, item.name]))"),
                "the picker follows the offered classes, not every snapshot");
        assertEquals(1, occurrences(script, "select.replaceChildren("),
                "the option list is rebuilt in exactly one place");
        assertEquals(1, occurrences(script, "select.value = resultsClassIndex"),
                "the value is assigned in exactly one place");

        int guard = script.indexOf("if (signature !== renderedClasses)");
        int rebuild = script.indexOf("select.replaceChildren(");
        int value = script.indexOf("select.value = resultsClassIndex");
        int afterBlock = script.indexOf("const live = classes.find");
        assertTrue(guard > 0, "the rebuild is guarded by the class signature");
        assertTrue(guard < rebuild && rebuild < afterBlock,
                "the option list is only replaced inside the guard");
        assertTrue(guard < value && value < afterBlock,
                "the selected value is only reassigned inside the guard");

        // Die bestaetigte Auswahl bleibt Sache des change-Listeners.
        assertTrue(script.contains("resultsClassIndex = Number(select.value)"),
                "a confirmed choice is still stored");
        // LIVE bleibt von der Auswahl unabhaengig und folgt weiter der uebertragenen Klasse.
        assertTrue(script.contains("if (state.currentFinish) liveClassIndex = state.currentFinish.classIndex;"),
                "LIVE keeps following the transmitted class");
    }

    @Test
    void keepsViewsPublicOnlyRevisionGuardCurrentFinishAndConditionalMessages() throws Exception {
        String html = resource("/web-viewer/viewer.html");
        String script = resource("/web-viewer/viewer.js");

        assertTrue(html.contains("data-view=\"startlist\""));
        assertTrue(html.contains("data-view=\"live\""));
        assertTrue(html.contains("data-view=\"results\""));
        assertEquals(1, occurrences(html, "view active"));
        assertTrue(script.contains("message.publicationRevision < publicationRevision"));
        assertTrue(script.contains("index === highlighted"));
        // Die Regel ist unveraendert: nur wenn der Veranstalter Nachrichten zeigt und eine
        // vorliegt. Die Null-Sicherheit kam dazu, weil die Kopfzeile jetzt auch ohne Daten
        // gerendert wird, sobald die Verbindung fehlt.
        assertTrue(script.contains(
                "Boolean(display?.showPublicMessages) && Boolean(state?.message)"));
        assertTrue(script.contains("publicMessage.hidden = !visible"));
        assertFalse(script.contains("BridgeConfig"));
        assertFalse(script.contains("/bridge/"));
        assertFalse(script.contains("/api/v1/config"));
    }

    @Test
    void keepsDynamicColumnsStickyHeaderAndOneBasedHumanRound() throws Exception {
        String script = resource("/web-viewer/viewer.js");
        String css = resource("/web-viewer/viewer.css");

        for (String header : new String[]{"Verein", "Vbd", "Nation", "Schießen"}) {
            assertTrue(script.contains("header === '" + header + "'"), "missing column rule " + header);
        }
        assertTrue(script.indexOf("node.createTHead()") < script.indexOf("node.createTBody()"));
        assertTrue(css.contains("th{position:sticky;top:calc(var(--header-height,0px) + var(--event-height,0px) + var(--tabs-height) + var(--sticky-context,0px));"),
                "column heads stay visible below header, tabs and, in LIVE, the class line while the page scrolls");
        assertTrue(css.contains("header{position:sticky;top:0;"), "the header with time and status stays visible");
        assertTrue(css.contains(".tabs{position:sticky;top:calc(var(--header-height,0px) + var(--event-height,0px));"));
        assertTrue(css.contains("#live .context{position:sticky;top:calc(var(--header-height,0px) + var(--event-height,0px) + var(--tabs-height));"),
                "LIVE keeps the shown class and round visible");
        assertTrue(css.contains(".table-wrap{width:fit-content;max-width:100%;overflow:visible"),
                "no scroll area of its own: the table fits, and the sticky heads follow the page");
        assertTrue(css.contains("table{--cell-pad:10px;border-collapse:collapse;font-size:16px;"),
                "table content stays readable on the standard display");
        assertTrue(css.contains("@media(min-width:768px){table{font-size:18px}}"),
                "#133: from tablet width the table is 18 px; only the width decides, so browser zoom always enlarges it");
        assertFalse(script.contains("maxTableFont"), "no font that follows the window width and would undo the browser zoom");
        assertTrue(css.contains("@media(min-width:521px) and (max-height:800px){header{min-height:38px;"),
                "#133: low windows get a flatter header, tabs and context so more rows stay visible");
        assertTrue(css.contains(".brand span{display:none}.clock{flex-direction:row;"),
                "the clock keeps its label in low windows, next to the time");
        assertTrue(css.contains("th{position:sticky;top:calc(var(--header-height,0px) + var(--event-height,0px) + var(--tabs-height) + var(--sticky-context,0px));z-index:1;background:var(--surface-alt);color:var(--ink);font-size:max(13px,.8125em);"),
                "headers remain smaller than table content");
        assertTrue(css.contains("th.numeric-cell,td.numeric-cell{text-align:right}"),
                "numeric cells are right aligned semantically");
        assertFalse(css.contains("nth-child(2),td:nth-child(2)"),
                "alignment does not depend on global column positions");
        assertTrue(script.contains("const NUMERIC_COLUMNS = new Set"),
                "renderer marks numeric and time columns explicitly");
        assertTrue(script.contains("function displayRoundOrHeat(rawRoundOrHeat) { return rawRoundOrHeat + 1; }"));
        assertTrue(script.contains("displayRoundOrHeat(state.competition.roundOrHeat)"));
    }

    /**
     * #188, PRODUCT_SPEC §2 and §10: a smaller screen never restricts access to the public data.
     * The table steps through four levels until it fits; rank or start time, name, time and gap
     * are never hidden, and whatever a level hides stays reachable in the participant details.
     */
    @Test
    void jumpingFromWinSpringenIsShownAsDelivered() throws Exception {
        String script = resource("/web-viewer/viewer.js");
        assertTrue(script.contains("if (type === 'Sprungwettkampf') return 'Durchgang';"),
                "#225: in a jumping competition the section is the round, \"Durchgang\"");
        assertTrue(script.contains("const TIME_HEADERS = ['Gesamtzeit', 'Laufzeit', 'Total'];"),
                "the score stays visible like a time");
        assertTrue(script.contains("const LATE_HEADERS = ['Schießen', '1. Weite', '2. Weite'];"),
                "the distances move into the details last");
        for (String header : new String[]{"'1. Weite'", "'2. Weite'", "'Total'", "'km/h'", "'Wind'", "'Luke'"}) {
            assertTrue(script.substring(script.indexOf("const NUMERIC_COLUMNS")).contains(header), "numeric " + header);
        }
        assertFalse(script.contains("WinSpringen'"), "no special path per source, only headers and competition type");
    }

    @Test
    void smallScreensKeepEveryPublicValueReachableWithoutSideScrolling() throws Exception {
        String script = resource("/web-viewer/viewer.js");
        String css = resource("/web-viewer/viewer.css");

        for (String role : new String[]{
                "if (header === name) return 'name';",
                "if (header === 'Rang' || header === 'Platz' || header === 'Startzeit') return 'lead';",
                "if (header === time) return 'time';",
                "if (header === 'Rückstand') return time ? 'gap' : 'keep';",
                "if (header === 'Name, Vorname' && name === 'Staffel') return 'runner';",
                "if (header === 'StNr') return rank ? 'bib-paired' : 'bib';",
                "if (LATE_HEADERS.includes(header)) return 'shooting';",
                "if (ORIGIN_HEADERS.includes(header)) return 'origin';",
                "return 'master';"}) {
            assertTrue(script.contains(role), "columns are recognised by their header only: " + role);
        }
        int from = script.indexOf("function hiddenAt(role, level) {");
        String hiddenAt = script.substring(from, script.indexOf("\n}", from));
        assertTrue(hiddenAt.contains("if (role === 'master') return level >= 1;"));
        assertTrue(hiddenAt.contains("if (role === 'origin') return level === 1;"),
                "club, association and nation return below the name from level 2");
        assertTrue(hiddenAt.contains("if (role === 'bib-paired' || role === 'bib') return level >= 3;"));
        assertTrue(hiddenAt.contains("if (role === 'shooting') return level >= 4;"),
                "shooting is the last column to move into the details");
        for (String kept : new String[]{"'lead'", "'name'", "'time'", "'gap'", "'runner'", "'keep'"}) {
            assertFalse(hiddenAt.contains(kept), "never hidden: " + kept);
        }
        assertTrue(script.contains("const MAX_LEVEL = 4;"));
        assertTrue(css.contains(".l1 .c-master,.l1 .c-origin{display:none}"));
        assertTrue(css.contains(".l2 .c-gap,.l2 .c-bib-paired,.l2 .c-runner,.l2 .c-class{display:none}"));
        assertTrue(css.contains(".l2 .sub{display:block}"), "from level 2 the paired values stand below");
        assertTrue(css.contains(".l3 .c-bib,.l3 .c-lead .sub{display:none}"));
        assertTrue(css.contains(".l4 .c-shooting{display:none}"));
        for (String role : new String[]{"name", "lead", "time"}) {
            assertFalse(css.contains(".c-" + role + "{display:none"), "never hidden: " + role);
        }
        assertFalse(css.contains("nth-last-child") || css.contains("nth-child(n+"),
                "no column is hidden by its position: in a relay the last column is the runner name");
        assertFalse(css.contains("text-overflow:ellipsis"), "nothing is cut off");
        assertTrue(css.contains(".l2 .c-name{white-space:normal;overflow-wrap:break-word}"),
                "on two-line rows the name wraps instead of widening the table");
        assertTrue(script.contains("if (node.offsetWidth > width) return false;"),
                "a level only counts as fitting without side scrolling");
        assertEquals(1, occurrences(script, "document.createElement('table')"),
                "start list, LIVE and results share one table");
        assertTrue(script.contains("renderTable(target, String(item.index),"));
        assertTrue(script.contains("renderTable(target, item.name,"));
    }

    /** #188: open details belong to the participant and survive every live update. */
    @Test
    void participantDetailsSurviveLiveUpdatesAndTheTableDoesNotJump() throws Exception {
        String script = resource("/web-viewer/viewer.js");

        assertTrue(script.contains(
                        "tr.dataset.key = `${target.id}|${classKey}|${row[bib] || row[name] || `#${index}`}`;"),
                "details are remembered per participant, not per row position");
        assertTrue(script.contains("const open = values.length > 0 && openDetails.has(tr.dataset.key);"),
                "a rebuilt table reopens the remembered details");
        assertTrue(script.contains("tr.querySelector('.row-toggle').setAttribute('aria-expanded', String(open));"),
                "the toggle tells assistive technology whether the details are open");
        assertTrue(script.contains("let step = layoutSteps.get(key) ?? 0;")
                        && script.contains("while (step < MAX_STEP && !fits(meta, width, step)) step += 1;"),
                "a new result starts at the chosen step and only ever raises it, so the table does not jump");
        assertTrue(script.contains("setStep(node, step);\n  applyDetails(target);\n  target.replaceChildren(node);"),
                "the table is inserted with its level and open details, so it never gets shorter in between");
        assertTrue(script.contains("if (window.scrollY !== scroll) window.scrollTo(window.scrollX, scroll);"),
                "measuring never moves the viewer's scroll position");
        assertTrue(script.contains("detail.textContent = value;"), "details are written as text");
    }

    /**
     * #188, PRODUCT_SPEC §10: LIVE follows WinLaufen on screen too. A new finish and opening LIVE
     * bring the current finisher into view; the leader stays visible below the column heads.
     */
    @Test
    void liveKeepsTheCurrentFinisherAndTheLeaderInView() throws Exception {
        String script = resource("/web-viewer/viewer.js");
        String css = resource("/web-viewer/viewer.css");

        assertTrue(script.contains("if (!view.classList.contains('active') || !row || (!opened && key === shownFinish)) return;"),
                "only LIVE scrolls, and only for a new finish or when LIVE is opened");
        assertTrue(script.contains("const view = document.querySelector('#live');"));
        assertEquals(3, occurrences(script, "showCurrentFinish("),
                "one definition, one call after LIVE is drawn, one when LIVE is opened");
        assertTrue(script.contains("+ (leader && leader !== row ? leader.getBoundingClientRect().height : 0);"),
                "the current finisher never hides below the pinned leader");
        assertTrue(script.contains("const covered = headerCover() + ['#event', '.tabs', '#live .context', '#live thead']"),
                "nor below the rows that stay at the top");
        assertTrue(script.contains("snapshot.rows.map(row => columns.map(column => row[column.index] ?? '')), highlighted, true);"),
                "result tables pin their first row");
        assertTrue(script.contains("item.entries.map(entry => columns.map(column => column.value(entry) || '')), -1);"),
                "the start list has no leader and pins nothing");
        assertTrue(css.contains(".pin-leader tbody tr:first-child td{position:sticky;top:calc(var(--header-height,0px) + var(--event-height,0px) + var(--tabs-height) + var(--sticky-context,0px) + var(--head-height,0px));z-index:1;background:var(--leader);font-weight:700;"),
                "the leader is pale gold, bold and stays below the column heads");
        assertTrue(css.contains(".pin-leader tbody tr.current:first-child td{background:inherit;"),
                "if the leader is the current finish, its blue wins");
        assertTrue(css.contains("--leader:#3a3217;") && css.contains("--leader:#f8ebb8;"),
                "the leader colour is a domain colour for both modes");
        assertTrue(css.contains("box-shadow:inset 0 -2px var(--line)}"),
                "sticky heads draw their own separator, collapsed borders would not stay with them");
    }

    /** #188, PRODUCT_SPEC §2: technical status takes a symbol; the details open on a tap. */
    @Test
    void technicalStatusTakesOnlyASymbolAndKeepsDisturbancesUnmistakable() throws Exception {
        String html = resource("/web-viewer/viewer.html");
        String css = resource("/web-viewer/viewer.css");
        String script = resource("/web-viewer/viewer.js");

        assertTrue(html.contains("<button type=\"button\" id=\"status-button\" class=\"status-button\" aria-expanded=\"false\" aria-controls=\"status-panel\""),
                "the symbol is a real button that opens the panel");
        assertTrue(html.contains("<div id=\"status-panel\" class=\"status-panel\" hidden>"));
        assertTrue(html.indexOf("id=\"mode-toggle\"") < html.indexOf("id=\"status-button\"")
                        && html.indexOf("id=\"mode-toggle\"") < html.indexOf("id=\"status-panel\""),
                "the light/dark switch stands visibly in the header, next to the status symbol");
        assertTrue(css.contains(".mode-toggle:before{content:\"\\263E\\FE0E\";")
                        && css.contains("[data-mode=\"dark\"] .mode-toggle:before{content:\"\\2600\\FE0E\"}"),
                "a moon switches to dark, a sun to light; the word stays for screen readers");
        assertTrue(css.contains(".status-button .pill{font-size:0;gap:0}"), "no word next to the symbol");
        assertTrue(css.contains(".status-button .stale:before{width:15px;height:13px;border-radius:0;clip-path:polygon("),
                "a warning differs in shape, not only in colour");
        assertTrue(css.contains(".status-button .disconnected:before{content:\"\\00D7\""),
                "an error shows a cross");
        assertTrue(script.contains("statusButton.setAttribute('aria-label', `Verbindung: ${health.textContent}`);"),
                "screen readers still hear the word");
        assertTrue(script.contains("statusBar.hidden = !notice;"), "a disturbance adds the one-line bar");
        assertTrue(script.contains("if (!statusPanel.hidden) setPanel(false);"), "Escape closes the panel first");
    }

    @Test
    void showsTheSpeakerWebProductNameAndTheSurfaceName() throws Exception {
        String html = resource("/web-viewer/viewer.html");

        assertTrue(html.contains("<title>Live-Ergebnisse · Sprecher-Web</title>"),
                "the browser tab names the surface and the product");
        assertTrue(html.contains(
                        "<span class=\"brand\">Sprecher-Web<span>Live-Ergebnisse aus WinLaufen und WinSpringen</span></span>"),
                "the header names the product and where the shown data comes from");
        assertFalse(html.contains("WinLaufen Sprecher Web"), "the former product name is gone");
        assertFalse(html.contains("WinLaufen Web"), "the former ambiguous product name is gone");
        assertFalse(html.contains("Live-Ergebnisse für WinLaufen"),
                "the subtitle names the data source, it does not claim to be a product for WinLaufen");
    }

    @Test
    void showsTheMavenProjectVersionAndTheGitBuildIdInADiscreetFooter() throws Exception {
        String html = resource("/web-viewer/viewer.html");
        String css = resource("/web-viewer/viewer.css");
        String version = System.getProperty("product.version");
        // Without git metadata the plugin publishes nothing and the POM fallback applies.
        String buildId = System.getProperty("git.commit.id.describe", "unbekannt");

        assertNotNull(version, "the build passes the Maven project version to this test");
        assertTrue(html.contains("<footer class=\"version\">Sprecher-Web · Version " + version
                        + " · Build " + buildId + "</footer>"),
                "the footer shows exactly the built version and commit, never a hand-written copy");
        assertTrue(buildId.matches("unbekannt|[0-9a-f]{7,40}(-dirty)?"),
                "the build id stays an abbreviated commit id and never becomes a release tag");
        assertFalse(html.contains("${"), "no unresolved build placeholder reaches the browser");
        assertTrue(html.indexOf("<footer") > html.indexOf("</main>"),
                "the version stays below the content and never takes header space");
        assertTrue(css.contains("footer.version{position:sticky;bottom:0;"),
                "the narrow footer stays discreetly visible at the bottom");
        assertTrue(css.contains("body{display:flex;flex-direction:column;min-height:100vh;")
                        && css.contains("main{flex:1 0 auto;"),
                "the footer never moves with every finish");
    }

    @Test
    void temporarilyHighlightsTheCurrentFinishRow() throws Exception {
        String css = resource("/web-viewer/viewer.css");
        assertTrue(css.contains("tbody tr.current"), "the current finish row keeps a marker");
        assertTrue(css.contains("@keyframes arrival"), "the arrival emphasis must fade out again");
        assertTrue(css.contains("animation:arrival"));
        assertTrue(css.contains("prefers-reduced-motion"), "motion must be avoidable");
    }

    /**
     * The shown time is the WinLaufen competition time, not a clock. It is produced by WinLaufen
     * alone; bridge, live server and browser only carry it. A standing clock is therefore a
     * truthful end-to-end sign that no fresh data is arriving, and must never be faked away.
     */
    @Test
    void showsExactlyTheCompetitionTimeWinLaufenDelivered() throws Exception {
        String script = resource("/web-viewer/viewer.js");

        assertTrue(script.contains("clock.textContent = state?.clock || '';"),
                "the shown time comes from the received state and from nothing else");
        assertTrue(script.contains("clockBox.hidden = !state?.clock;"),
                "#133: without a competition time from WinLaufen the header shows no clock at all");
        assertTrue(script.contains("statusClock.textContent = state?.clock ? 'aus WinLaufen, keine Uhr dieses Geräts' : 'nicht geliefert';"),
                "#133: the panel says the clock is missing, worded alike for WinLaufen and WinSpringen, which never sends one; no hint of a disturbance");
        assertFalse(resource("/web-viewer/viewer.html").contains("gerade nicht geliefert") || script.contains("gerade nicht geliefert"),
                "no word that suggests a passing disturbance");
        assertEquals(1, occurrences(script, "clock.textContent"),
                "there is exactly one place that writes the competition time");
        assertEquals("10:07:41", clockOfPublished("10:07:41"),
                "the public wire format carries the value through unchanged");
        assertEquals("27:00:03", clockOfPublished("27:00:03"),
                "even a value no local clock could produce is carried through unchanged");
    }

    @Test
    void neverProducesOrAdvancesACompetitionTimeOfItsOwn() throws Exception {
        String script = resource("/web-viewer/viewer.js");

        for (String forbidden : new String[]{"Date.now", "new Date", "getTime()", "toLocaleTime",
                "setInterval"}) {
            assertFalse(script.contains(forbidden),
                    "the viewer must not build a running clock of its own: " + forbidden);
        }
        // setTimeout bleibt erlaubt und noetig - aber nur fuer Link-Timeout und Reconnect.
        for (String allowed : new String[]{"setTimeout(linkTimedOut, LINK_TIMEOUT_MILLIS)",
                "reconnectTimer = setTimeout(action, RECONNECT_DELAYS_MILLIS[index])"}) {
            assertTrue(script.contains(allowed), "missing technical timer " + allowed);
        }
        assertEquals(2, occurrences(script, "setTimeout("),
                "the only timers are the link timeout and the reconnect delay");
    }

    /** The technical sign of life proves the link and nothing else. */
    @Test
    void aSignOfLifeNeverTouchesCompetitionStateOrTheRevisionGuard() throws Exception {
        String script = resource("/web-viewer/viewer.js");
        int guard = script.indexOf("if (message.type === 'heartbeat') return;");
        int revision = script.indexOf("message.publicationRevision < publicationRevision");
        int assignment = script.indexOf("state = message.state;");

        assertTrue(guard > 0, "a sign of life is recognised");
        assertTrue(guard < revision && guard < assignment,
                "it returns before the revision guard and before any state is adopted, so it can "
                        + "change neither the competition time nor the source health nor results");
        assertTrue(script.indexOf("noteTraffic();") < guard,
                "it still counts as proof that the link is alive");
        assertEquals("{\"type\":\"heartbeat\"}", PublicJson.heartbeat(),
                "the sign of life carries no state at all");
    }

    /**
     * With a working link the pill keeps showing the WinLaufen source health, so a live server
     * that is reachable while the source is gone reads as exactly that.
     */
    @Test
    void aWorkingLinkNeverPresentsAStaleSourceAsConnected() throws Exception {
        String script = resource("/web-viewer/viewer.js");

        assertTrue(script.contains("const shown = linkLive && state ? state.health : 'DISCONNECTED';"),
                "with a working link the source health decides, unchanged");
        assertFalse(java.util.regex.Pattern.compile("[^=!]=\\s*'CONNECTED'").matcher(script).find(),
                "the viewer never writes CONNECTED itself; it can only repeat the source health");
        assertTrue(script.contains("const notice = !linkLive ? 'Keine Verbindung · Ergebnisse nicht aktuell, es wird neu verbunden'"),
                "a healthy link shows no live server error, whatever the source health is");
        assertTrue(script.contains(": shown !== 'CONNECTED' ? `WinLaufen: ${health.textContent}` : '';"),
                "with a working link a disturbed source speaks for itself");
    }

    /**
     * The link to the live server, seen from this browser. It is not the health of the WinLaufen
     * source and not the state of the bridge, so these two must never be rendered as one.
     */
    @Test
    void showsConnectedOnlyWhileThisBrowserActuallyReceivesLiveData() throws Exception {
        String script = resource("/web-viewer/viewer.js");

        assertTrue(script.contains("const shown = linkLive && state ? state.health : 'DISCONNECTED';"),
                "without a working link the last reported source health is not shown as current");
        assertTrue(script.contains("health.textContent = sourceHealthText(shown, state?.clock);")
                        && script.contains("health.title = shown;")
                        && script.contains("health.className = `pill ${shown.toLowerCase()}`;"),
                "the pill renders the decided value, not the raw source health");
        assertFalse(script.contains("health.textContent = state.health"),
                "the old unconditional rendering of the source health is gone");
    }

    @Test
    void marksTheLastResultsAsNotCurrentWhileTheLinkIsDown() throws Exception {
        String html = resource("/web-viewer/viewer.html");
        String css = resource("/web-viewer/viewer.css");
        String script = resource("/web-viewer/viewer.js");

        assertTrue(html.contains("<div id=\"status-bar\" class=\"status-bar\" role=\"status\" hidden></div>\n</header>"),
                "the bar starts hidden, is announced to assistive technology and stays visible with the header");
        assertTrue(script.contains("'Keine Verbindung · Ergebnisse nicht aktuell, es wird neu verbunden'"),
                "the bar says plainly that there is no connection and the results are not current");
        assertTrue(script.contains("'Keine Verbindung, es wird automatisch neu verbunden'"),
                "the panel says that no manual action is required");
        assertFalse(java.util.regex.Pattern.compile("'[^'\\n]*Live-Server[^'\\n]*'").matcher(script).find()
                        || resource("/web-viewer/viewer.html").contains("Live-Server"),
                "#133: no text a viewer reads names the server by its technical term");
        assertTrue(script.contains("document.body.classList.toggle('link-lost', !linkLive);")
                        && script.contains("statusBar.hidden = !notice;"),
                "both markers follow the link state");
        assertTrue(css.contains("body.link-lost #clock,body.link-lost .view{opacity:.5}"),
                "clock and tables stay readable but are visibly marked as not current");
        // Die letzten Ergebnisse bleiben stehen: der Verbindungsverlust ruehrt keine Tabelle an.
        int from = script.indexOf("function linkTimedOut");
        assertTrue(from > 0, "the timeout handler exists");
        String timeoutBody = script.substring(from, script.indexOf("\n}", from));
        assertFalse(timeoutBody.contains("renderTables") || timeoutBody.contains("replaceChildren"),
                "losing the link never discards the last results");
    }

    @Test
    void reconnectsAutomaticallyWithABoundedBackoffAndNeverReloadsThePage() throws Exception {
        String script = resource("/web-viewer/viewer.js");

        assertTrue(script.contains("const RECONNECT_DELAYS_MILLIS = [0, 2000, 5000, 10000];"),
                "the browser reuses the bridge's output backoff: immediate, 2 s, 5 s, then 10 s");
        assertTrue(script.contains("retryLater(() => connect(runtime));"),
                "a closed socket is reconnected without any user action");
        assertTrue(script.contains("reconnectAttempt = 0;"),
                "a successful connection resets the backoff");
        assertTrue(script.contains(
                        "const index = Math.min(reconnectAttempt, RECONNECT_DELAYS_MILLIS.length - 1);"),
                "the delay never runs past the last step, so a long outage stays at 10 s");
        assertTrue(script.contains(".catch(() => { setLink(false); retryLater(start); });"),
                "a page opened during the outage retries instead of staying dead");
        assertFalse(script.contains("location.reload"),
                "a page reload is never the reconnect mechanism");
    }

    @Test
    void resetsTheRevisionGuardForEveryConnectionSoARestartedLiveServerIsAccepted() throws Exception {
        String script = resource("/web-viewer/viewer.js");
        int open = script.indexOf("socket.onopen");
        int message = script.indexOf("socket.onmessage");

        assertTrue(open > 0 && message > open, "the open handler is installed before the messages");
        assertTrue(script.substring(open, message).contains("publicationRevision = -1;"),
                "each new connection starts the guard over, because the counter belongs to one "
                        + "live server run");
        assertTrue(script.contains("message.publicationRevision < publicationRevision"),
                "within one connection the guard still rejects a lower revision");
    }

    @Test
    void treatsAMissingSignOfLifeAsALostLinkInsteadOfTrustingOnCloseAlone() throws Exception {
        String script = resource("/web-viewer/viewer.js");

        assertTrue(script.contains("const LINK_TIMEOUT_MILLIS = 6000;"),
                "three missed keepalives end the CONNECTED claim");
        assertEquals(6000, LiveWebSocketServer.BROWSER_KEEPALIVE_MILLIS * 3,
                "the viewer timeout stays exactly three server keepalive intervals; if the server "
                        + "cadence changes, this pair has to be decided again");
        // Der Wert liegt bewusst ueber dem 4-s-Stale-Fenster der WinLaufen-Quelle: eine ruhende
        // Veranstaltung sendet keine Zustandsaenderung und darf nicht als Ausfall erscheinen.
        assertTrue(LiveWebSocketServer.BROWSER_KEEPALIVE_MILLIS * 3 > 4000,
                "a quiet competition is never mistaken for a lost link");
        assertTrue(script.contains("linkTimer = setTimeout(linkTimedOut, LINK_TIMEOUT_MILLIS);"),
                "every received message rearms the timeout");
        assertTrue(script.contains("if (socket) socket.close();"),
                "a silently dead socket is closed so the normal reconnect path runs");
        assertTrue(script.contains("if (message.type === 'heartbeat') return;"),
                "a sign of life proves the link but never touches the shown state");
    }

    private static String clockOfPublished(String clock) throws Exception {
        PublishedState published = new PublishedState(1, "stream", 1,
                new CanonicalState(SourceHealth.CONNECTED, clock, null, null, null),
                PresentationConfig.defaults(), SourceHealth.CONNECTED, true, 1_000, 1_000,
                ClockMeasurement.none());
        return MAPPER.readTree(PublicJson.state(published)).get("state").get("clock").asText();
    }

    /** Mirrors the viewer's {@code visibleColumn} rule against the real published JSON. */
    private static void assertProjection(PresentationConfig presentation, List<String> expectedHeaders,
                                         List<String> expectedRow) {
        JsonNode state;
        try {
            state = MAPPER.readTree(PublicJson.state(new PublishedState(1, "stream", 1,
                    biathlonState(), presentation, SourceHealth.CONNECTED, true, 1_000, 1_000,
                ClockMeasurement.none())));
        } catch (Exception ex) {
            throw new AssertionError(ex);
        }
        JsonNode snapshot = state.get("state").get("competition").get("classes").get(0).get("snapshot");
        JsonNode display = state.get("presentation");

        List<String> headers = new ArrayList<>();
        List<String> cells = new ArrayList<>();
        for (int index = 0; index < snapshot.get("headers").size(); index++) {
            String header = snapshot.get("headers").get(index).asText();
            if (visibleColumn(header, display)) {
                headers.add(header);
                cells.add(snapshot.get("rows").get(0).get(index).asText());
            }
        }
        assertEquals(expectedHeaders, headers);
        assertEquals(expectedRow, cells);
    }

    private static boolean visibleColumn(String header, JsonNode display) {
        return switch (header) {
            case "Verein" -> display.get("showClub").asBoolean();
            case "Vbd" -> display.get("showAssociation").asBoolean();
            case "Nation" -> display.get("showNation").asBoolean();
            case "Schießen" -> display.get("showShooting").asBoolean();
            default -> true;
        };
    }

    /** Mirrors the viewer's LIVE class rule: every snapshot adopts the transmitted class. */
    private static Integer liveClassIndex(Integer previous, JsonNode message) {
        JsonNode finish = message.get("state").get("currentFinish");
        return finish.isNull() ? previous : finish.get("classIndex").asInt();
    }

    private static PublishedState published(long revision, int reportingClass) {
        List<CompetitionClass> classes = List.of(
                new CompetitionClass(0, "U13 m", 0, new ClassSnapshot(revision,
                        List.of("Rang", "StNr"), List.of(List.of("1", "101")))),
                new CompetitionClass(1, "U13 w", 0, new ClassSnapshot(revision,
                        List.of("Rang", "StNr"), List.of(List.of("1", "201")))));
        var competition = new Competition("Standardwettkampf", 1, 2, 0, 0, classes);
        var state = new CanonicalState(SourceHealth.CONNECTED, "12:00:00", competition,
                new CurrentFinish(reportingClass, 0, revision), null);
        return new PublishedState(revision, "stream", revision, state,
                PresentationConfig.defaults(), SourceHealth.CONNECTED, true, 1_000, 1_000,
                ClockMeasurement.none());
    }

    private static CanonicalState biathlonState() {
        var table = new ClassSnapshot(1, BIATHLON_HEADERS, List.of(BIATHLON_ROW));
        var competition = new Competition("Biathlon", 1, 1, 0, 0,
                List.of(new CompetitionClass(0, "U15 m", 0, table)));
        return new CanonicalState(SourceHealth.CONNECTED, "12:00:00", competition,
                new CurrentFinish(0, 0, 1), null);
    }

    private static List<String> without(String header) {
        return BIATHLON_HEADERS.stream().filter(value -> !value.equals(header)).toList();
    }

    private static List<String> withoutCell(int index) {
        List<String> row = new ArrayList<>(BIATHLON_ROW);
        row.remove(index);
        return row;
    }

    /** #27: tokens copied unchanged, no colour value outside "Fachfarben", one switch for light and dark. */
    @Test
    void followsTheUiStandardOfTheProductFamily() throws Exception {
        assertEquals("3e998edb97ebc0d7e38ebbe663a64c602c4d8eb1eacf2e4c432eb50c68d4159c",
                java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                        .digest(resource("/web-viewer/ui-tokens.css").getBytes(StandardCharsets.UTF_8))),
                "ui-tokens.css is copied unchanged; a new version replaces file and checksum together");
        String html = resource("/web-viewer/viewer.html");
        String css = resource("/web-viewer/viewer.css");
        String script = resource("/web-viewer/viewer.js");

        assertTrue(html.contains("<html lang=\"de\" data-mode=\"light\" data-density=\"comfortable\">"),
                "light is the default for speakers and spectators");
        assertTrue(html.indexOf("/assets/ui-tokens.css") < html.indexOf("/assets/viewer.css"));
        assertTrue(html.contains("localStorage.getItem('rp-mode')"), "the stored mode applies before the first paint");
        assertTrue(html.contains("<button type=\"button\" id=\"mode-toggle\" class=\"mode-toggle\">Dunkel</button>"));
        assertTrue(script.contains("try { localStorage.setItem('rp-mode', next); } catch (e) {}"));
        // #133: Bedienelemente ein- und ausblenden, je Geraet gemerkt, vor dem ersten Zeichnen angewendet.
        assertTrue(html.contains("if (localStorage.getItem('sw-reduced') === '1') document.documentElement.classList.add('reduced');"));
        assertTrue(html.contains("<button type=\"button\" id=\"reduce-toggle\" class=\"reduce-toggle\" aria-pressed=\"false\" aria-label=\"Bedienelemente ausblenden\""));
        assertTrue(script.contains("try { localStorage.setItem('sw-reduced', on ? '1' : '0'); } catch (e) {}"));
        assertTrue(script.contains("const label = on ? 'Bedienelemente einblenden' : 'Bedienelemente ausblenden';"),
                "the button names what it does and reports its state");
        assertTrue(script.contains("if (!statusPanel.hidden) setPanel(false); else if (document.documentElement.classList.contains('reduced')) setReduced(false);"),
                "Escape restores the normal view");
        assertTrue(css.contains(".reduced .brand,.reduced .mode-toggle,.reduced .clock small,.reduced .tabs,.reduced footer.version,.reduced .search,.reduced .class-nav>button,.reduced #startlist-position{display:none}"),
                "title, tabs, footer and controls step back; event, class, round and table stay");
        assertTrue(css.contains(".reduced header:not(:has(.status-bar:not([hidden]))){position:fixed;"),
                "a disruption brings back the full header with the red bar");
        assertTrue(css.contains("html.reduced{--tabs-height:0px}"));
        assertTrue(script.contains("return getComputedStyle(header).position === 'fixed' ? 0 : header.getBoundingClientRect().height;"),
                "the floating header pushes nothing down");
        assertTrue(script.contains("=== 'dark' ? 'Hell' : 'Dunkel'"), "the button names the target mode");
        String outsideDomainColours = css.replaceAll("(?s)/\\* Fachfarben:.*?\\*/\\n[^\\n]*\\n[^\\n]*\\n", "");
        assertTrue(outsideDomainColours.length() < css.length(), "the named block Fachfarben exists");
        assertFalse(java.util.regex.Pattern.compile(":[^;{}]*(#[0-9a-fA-F]{3,8}\\b|rgb\\(|hsl\\()")
                .matcher(outsideDomainColours).find(), "no colour value outside ui-tokens.css and Fachfarben");
        assertFalse(css.contains("prefers-color-scheme"), "the operator decides, not the operating system");
    }

    /** #24: the time says where it comes from; the current finish is blue, connected stays green. */
    @Test
    void labelsTheCompetitionTimeAndHighlightsTheCurrentFinishInBlue() throws Exception {
        String html = resource("/web-viewer/viewer.html");
        String css = resource("/web-viewer/viewer.css");
        assertTrue(html.contains("<span class=\"clock\" id=\"clock-box\" title=\"Wettkampfzeit aus WinLaufen, keine Uhr dieses Geräts\" hidden><small>Wettkampfzeit (WinLaufen)</small><strong id=\"clock\"></strong></span>"),
                "the time says where it comes from and stays hidden until WinLaufen delivers one");
        assertTrue(css.contains(".clock[hidden]{display:none}"));
        assertTrue(css.contains("tbody tr.current{background:var(--current);box-shadow:inset 4px 0 var(--current-bar);"));
        assertTrue(css.contains("[data-mode=\"light\"]{--current:#d7e7f8;"));
        assertTrue(css.contains(".connected:before{background:var(--rp-ok)}"));
    }

    /** #133: the second line stays legible on phones, also in the current finish; pickers stand by their title. */
    @Test
    void keepsTheSecondLineLegibleAndThePickersNextToTheirTitle() throws Exception {
        String css = resource("/web-viewer/viewer.css");
        assertTrue(css.contains(".sub{display:none;font-size:max(12px,.75em);"), "the second line carries the gap and is not smaller than 12 px");
        assertTrue(css.contains("th,td{padding:4px 5px}th{font-size:max(12px,.8125em)}"), "column heads on phones are not smaller than 12 px");
        assertTrue(css.contains("tbody tr.current .sub{color:var(--ink)}"),
                "grey on the blue of the current finish and its flash stays below 4.5 to 1, so the second line uses the ink colour");
        assertTrue(css.contains(".context{display:flex;align-items:center;justify-content:flex-start;"),
                "class and round pickers stand next to the title instead of in the middle of the line");
        assertTrue(css.contains("main{flex:1 0 auto;width:100%;max-width:1600px;"),
                "#133: no fixed narrower width; wide screens keep room for more values");
    }

    /**
     * #133, PRODUCT_SPEC §10: a table is as wide as its content, never wider than the room, with no
     * fixed maximum. A table that does not fit first moves its columns closer together and only
     * then moves values into the details.
     */
    @Test
    void tablesAreAsWideAsTheirContentAndTightenBeforeHidingValues() throws Exception {
        String script = resource("/web-viewer/viewer.js");
        String css = resource("/web-viewer/viewer.css");
        assertFalse(css.contains("table{width:100%"), "the table no longer stretches its columns across the screen");
        assertTrue(css.contains(".table-wrap{width:fit-content;max-width:100%;"), "the frame follows the table, up to the full width");
        assertTrue(css.contains("th,td{padding:5px var(--cell-pad);"));
        assertTrue(css.contains("table.tight{--cell-pad:6px}"), "tight cells come before any value moves into the details");
        assertTrue(css.contains(".table-wrap:has(>.compact-empty){background:none;border:0}"), "a note alone is not framed twice");
        assertTrue(script.contains("function roomFor(target) { return target.parentElement.clientWidth - (target.offsetWidth - target.clientWidth); }"),
                "the room is measured where the frame may grow, not at the frame that follows the content");
        assertTrue(script.contains("const width = roomFor(target);"));
        assertTrue(script.contains("${roomFor(target)}`; }"), "the remembered step belongs to the room, not to the current frame width");
        assertTrue(script.contains("const MAX_STEP = MAX_LEVEL + 1;"));
        assertTrue(script.contains("function levelOf(step) { return Math.max(0, step - 1); }"),
                "step 0 is level 0 with full spacing, step 1 level 0 tight, every later step one level more");
        assertTrue(script.contains("node.classList.toggle('tight', step > 0);"), "once tight, higher levels stay tight");
        assertTrue(script.contains("return level < 2 || !name || node.offsetWidth < width\n"),
                "names only wrap in a table that needs the whole room, so only then does the name need its minimum");
    }

    /** #27: the words for the source health exist once in meaning: Bridge Control shows the same. */
    @Test
    void bridgeControlAndWebViewShowTheSameSourceHealthText() throws Exception {
        java.util.regex.Pattern block = java.util.regex.Pattern.compile("(?s)const SOURCE_HEALTH_TEXT = \\{.*?\\};");
        var viewer = block.matcher(resource("/web-viewer/viewer.js"));
        var control = block.matcher(java.nio.file.Files.readString(java.nio.file.Path.of(
                "..", "bridge", "src", "main", "resources", "bridge-control", "control.js")));
        assertTrue(viewer.find() && control.find());
        assertEquals(control.group(), viewer.group());
        for (SourceHealth health : SourceHealth.values()) {
            assertTrue(viewer.group().contains(health.name() + ": '"), "missing text for " + health);
        }
        assertTrue(viewer.group().contains("CONNECTED: 'Daten aktuell'"));
        assertTrue(viewer.group().contains("STALE: 'Keine aktuellen Daten'"));
        assertTrue(viewer.group().contains("DISCONNECTED: 'Keine Verbindung'"));
        // #115: connected without a competition time reads „Verbunden“, the same in both interfaces.
        java.util.regex.Pattern words = java.util.regex.Pattern.compile("(?s)function sourceHealthText\\(state, clock\\) \\{.*?\\n\\}");
        var viewerWords = words.matcher(resource("/web-viewer/viewer.js"));
        var controlWords = words.matcher(java.nio.file.Files.readString(java.nio.file.Path.of(
                "..", "bridge", "src", "main", "resources", "bridge-control", "control.js")));
        assertTrue(viewerWords.find() && controlWords.find());
        assertEquals(controlWords.group(), viewerWords.group());
        assertTrue(viewerWords.group().contains("if (state === 'CONNECTED' && !clock) return 'Verbunden';"));
    }

    private static String resource(String name) throws Exception {
        try (var input = WebViewerContractTest.class.getResourceAsStream(name)) {
            assertNotNull(input, "missing resource " + name);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static int occurrences(String value, String needle) {
        return (value.length() - value.replace(needle, "").length()) / needle.length();
    }

    /** #14: behind a TLS reverse proxy the browser uses the page's own address, not port 44441. */
    @Test
    void behindAReverseProxyTheBrowserUsesTheAddressOfThePage() throws Exception {
        String script = resource("/web-viewer/viewer.js");
        assertTrue(script.contains("if (location.protocol === 'https:') return `wss://${location.host}${runtime.webSocketPath}`;"),
                "https means a proxy in front; the WebSocket path is reached through it");
        assertTrue(script.contains("return `ws://${location.hostname}:${runtime.webSocketPort}${runtime.webSocketPath}`;"),
                "without a proxy the reported port stays in use");
        assertTrue(script.contains("socket = new WebSocket(webSocketUrl(runtime));"));
    }


    /**
     * #189: Results offer a picker for the delivered rounds of a class as soon as there is more than
     * one table (heats of a technique sprint, legs of a relay, timings of a standard competition),
     * for every competition form alike. Only rounds with results are offered; the choice stays while
     * results update; without a choice or if the class lacks that round, the newest table is shown.
     * LIVE always shows the newest table and names it; "Heat" for the competition types with heats (#200).
     */
    @Test
    void resultsOfferTheDeliveredRoundsAndLiveNamesTheReportedOne() throws Exception {
        String script = resource("/web-viewer/viewer.js");
        String html = resource("/web-viewer/viewer.html");

        assertTrue(html.contains("for=\"round-select\" hidden><span class=\"picker-label\" id=\"round-label\">Runde/Durchgang</span>"));
        assertTrue(script.contains("picker.hidden = rounds.length < 2;"), "a picker only with more than one table");
        assertTrue(script.contains("const shown = (resultsRound !== null && rounds.find(round => round.roundOrHeat === resultsRound)) || item?.snapshot;"),
                "the chosen round, else the newest table");
        assertTrue(script.contains("if (signature !== roundSelect.dataset.signature) {"),
                "an update does not rebuild, and so does not close, the picker");
        assertTrue(script.contains("const HEAT_COMPETITIONS = new Set(['Techniksprint', 'Alpine Fahrformen', 'Target Sprint']);"));
        assertTrue(script.contains("if (HEAT_COMPETITIONS.has(type)) return 'Heat';"),
                "#200: named after the competition type WinLaufen delivers, not after the start list");
        assertTrue(script.contains("return type === 'Standardwettkampf' ? 'Runde' : 'Runde/Durchgang';"),
                "#207: a timing position is a round, as WinLaufen calls it; other types stay neutral");
        assertTrue(script.contains("return ` · ${roundLabel()} ${displayRoundOrHeat(state.competition.roundOrHeat)}`;"),
                "LIVE names the reported round and has no picker of its own");
        assertTrue(script.contains("if (!state.competition || state.competition.type?.trim() === 'NK-Laufwettkampf') return '';"),
                "#250: the NK cross-country race has one section; WinSpringen's round number is not shown in LIVE");
        assertTrue(script.contains("const round = liveRoundText();"));
        assertFalse(html.contains("id=\"live-round\""), "no manual round choice in LIVE");
    }

    /**
     * #203: In a DSV sprint the round stays 0 and WinLaufen delivers each heat in H1, H2, … as
     * "Platz/Gruppe". Results offer "Prolog" (the table as delivered, the default) and every heat
     * with a result; a heat lists each group by place, always from the newest table, because a
     * correction makes WinLaufen form the groups of later heats again. Nothing is computed, rows
     * with "-/-" are left out, and rank, time and gap of the prolog are not shown in a heat. LIVE
     * keeps the table as delivered.
     */
    @Test
    void resultsOfADsvSprintListEachHeatByGroupAndPlaceFromTheNewestTable() throws Exception {
        String script = resource("/web-viewer/viewer.js");

        assertTrue(script.contains("const GROUP_HEAT_COMPETITIONS = new Set(['DSV-Sprint', 'DSV-Sprint mit FF']);"));
        assertTrue(script.contains("const PLACE_AND_GROUP = /^(\\d+)\\/(\\d+)$/;"), "only place/group, never -/-");
        assertTrue(script.contains("return heat && snapshot.rows.some(row => PLACE_AND_GROUP.test(row[column] ?? ''))"),
                "a heat is offered once it has a result");
        assertTrue(script.contains("roundSelect.replaceChildren(new Option('Prolog', ''),"),
                "the prolog comes first and is the table as delivered");
        assertTrue(script.contains("if (!shown) { snapshotTable(target, item, -1, 'Noch keine Ergebnisdaten verfügbar.'); return; }"),
                "without a choice, or a heat this class lacks, the table as delivered");
        assertTrue(script.contains("const snapshot = item.snapshot;"), "always the newest table");
        assertTrue(script.contains("return value ? [{place: value[1], group: value[2], row}] : [];"),
                "place and group as WinLaufen delivers them, rows without a result are left out");
        assertTrue(script.contains(".sort((a, b) => Number(a.group) - Number(b.group) || Number(a.place) - Number(b.place));"));
        assertTrue(script.contains("(column.header === 'StNr' || NAME_HEADERS.includes(column.header) || ORIGIN_HEADERS.includes(column.header))"),
                "rank, time and gap belong to the prolog");
        assertTrue(script.contains("if (heats.length) { renderGroupHeats(item, heats); return; }"));
        assertEquals(2, script.split("groupHeats\\(", -1).length - 1, "defined once and used by results only, not by LIVE");
    }
}
