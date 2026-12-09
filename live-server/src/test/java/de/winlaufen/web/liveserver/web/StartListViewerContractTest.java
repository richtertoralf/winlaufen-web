package de.winlaufen.web.liveserver.web;

import de.winlaufen.web.contract.StartListRow;
import de.winlaufen.web.liveserver.state.PublishedStartList;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Product semantics of the start-list view.
 *
 * <p>The project deliberately has no JavaScript runtime, so the rules the surface has to keep are
 * pinned by source assertions. What can be checked in Java — the message the browser actually
 * receives — is asserted against the real encoder.
 */
class StartListViewerContractTest {

    // --- The message a browser receives --------------------------------------------------------

    @Test
    void theBrowserMessageCarriesEveryFieldTheViewCanShow() throws Exception {
        PublishedStartList published = new PublishedStartList(3, "stream-a", 2, "IMPORT_XLSX",
                "Startliste.xlsx", List.of(new StartListRow("0012", "Schüler U12 m", "10:00:15",
                        "VOBORNÍKOVÁ", "Tereza", "SKP Jablonec", "Český svaz", "0.8", "2000", "w",
                        "CZE")));

        String json = PublicJson.startList(published);

        assertTrue(json.contains("\"type\":\"startlist\""));
        assertTrue(json.contains("\"publicationRevision\":3"));
        assertTrue(json.contains("\"generation\":2"));
        assertTrue(json.contains("\"source\":\"IMPORT_XLSX\""));
        assertTrue(json.contains("\"sourceLabel\":\"Startliste.xlsx\""));
        for (String field : new String[] {"\"bib\":\"0012\"", "\"className\":\"Schüler U12 m\"",
                "\"startTime\":\"10:00:15\"", "\"lastName\":\"VOBORNÍKOVÁ\"",
                "\"firstName\":\"Tereza\"", "\"club\":\"SKP Jablonec\"",
                "\"association\":\"Český svaz\"", "\"course\":\"0.8\"", "\"birthYear\":\"2000\"",
                "\"gender\":\"w\"", "\"nation\":\"CZE\""}) {
            assertTrue(json.contains(field), "missing " + field + " in " + json);
        }
    }

    /**
     * #193: the event line shows what the bridge resolved into the presentation, the operator's
     * entries before the competition file. The start list message stays without tender data.
     */
    @Test
    void theEventLineShowsTheResolvedEventOfThePresentation() throws Exception {
        de.winlaufen.web.contract.CompetitionInfo info = new de.winlaufen.web.contract.CompetitionInfo("2032", "Langlauf",
                List.of(new de.winlaufen.web.contract.CompetitionInfo.ListHead("Ergebnisliste", "Ergebnisliste",
                        "SV Beispiel", "SVS", "Beispiellauf", "Musterberg", "21.11.2031", "")),
                "", "", List.of(), List.of(), List.of(), List.of(), List.of(), null, null);
        PublishedStartList published = new PublishedStartList(4, "stream-a", 3, "IMPORT_WTK", "Beispiel.wtk",
                List.of(new StartListRow("1", "Herren 21", "11:00:00", "MUSTER", "Max", "", "", "",
                        "", "", "")), List.of(), info);
        String script = resource("/web-viewer/viewer.js");
        String html = resource("/web-viewer/viewer.html");

        assertFalse(PublicJson.startList(published).contains("competitionInfo"),
                "the browser start list message carries no tender data; one way for the event only");
        assertTrue(script.contains("const event = display?.event;"),
                "the viewer reads the event the bridge resolved");
        assertFalse(script.contains("listHeads"), "the viewer never picks list heads itself");
        assertTrue(script.contains("block.hidden = !event;"), "no event, no event line");
        assertTrue(html.indexOf("id=\"event\"") < html.indexOf("<nav class=\"tabs\""),
                "the event stands above the tabs, as at Race Result");
        String css = resource("/web-viewer/viewer.css");
        assertTrue(css.contains(".event{position:sticky;top:var(--header-height,0px);"),
                "date, place and title stay visible while the page scrolls");
    }

    @Test
    void anAbsentStartListIsExpressibleForTheBrowserToo() {
        String json = PublicJson.startList(PublishedStartList.empty());

        assertTrue(json.contains("\"generation\":0"));
        assertTrue(json.contains("\"entries\":[]"));
    }

    @Test
    void valuesThatLookLikeMarkupOrJsonStayData() {
        PublishedStartList published = new PublishedStartList(1, "s", 1, "IMPORT_CSV", "x.csv",
                List.of(new StartListRow("1", "<script>", "", "\"quote\"\\", "Zeile\nUmbruch", "",
                        "", "", "", "", "")));

        String json = PublicJson.startList(published);

        assertTrue(json.contains("\\\"quote\\\"\\\\"), "quotes and backslashes are escaped");
        assertTrue(json.contains("Zeile\\nUmbruch"), "a line break never breaks the message");
        assertFalse(json.contains("Zeile\nUmbruch"));
    }

    @Test
    void theStartListIsNotPartOfTheStateMessage() throws Exception {
        String script = resource("/web-viewer/viewer.js");

        assertFalse(PublicJson.state(de.winlaufen.web.liveserver.state.PublishedState.empty())
                .contains("startlist"), "the frequent state message never carries participants");
        assertTrue(script.contains("if (message.type === 'startlist')"),
                "the viewer routes the start list as its own message");
    }

    // --- The surface ---------------------------------------------------------------------------

    @Test
    void theStartListViewReplacedThePlaceholder() throws Exception {
        String html = resource("/web-viewer/viewer.html");

        assertTrue(html.contains("id=\"startlist-table\""), "the view has a real table area");
        assertTrue(html.contains("id=\"startlist-class\""), "a class can be picked directly");
        assertFalse(html.contains("Noch keine Startlistendaten verfügbar."),
                "the placeholder of the version without start lists is gone");
    }

    @Test
    void classesArePagedWithPreviousAndNextAndAPositionCounter() throws Exception {
        String html = resource("/web-viewer/viewer.html");
        String script = resource("/web-viewer/viewer.js");

        assertTrue(html.contains("id=\"startlist-previous\""));
        assertTrue(html.contains("id=\"startlist-next\""));
        assertTrue(html.contains("aria-label=\"Vorherige Klasse\""));
        assertTrue(html.contains("aria-label=\"Nächste Klasse\""));
        assertTrue(script.contains("`Klasse ${startListClassIndex + 1} von ${total}`"),
                "the view says which class of how many is shown");
    }

    @Test
    void navigationStopsAtTheEndsInsteadOfWrappingAround() throws Exception {
        String script = resource("/web-viewer/viewer.js");

        assertTrue(script.contains("if (next < 0 || next >= startListClasses.length) return;"),
                "stepping past an end does nothing");
        assertTrue(script.contains("startListPrevious.disabled = startListClassIndex === 0;"));
        assertTrue(script.contains("startListNext.disabled = startListClassIndex === total - 1;"));
    }

    /**
     * WinLaufen and the organiser already decided the order. Re-sorting it in the browser would
     * silently present a different start list than the one that was imported.
     */
    @Test
    void neitherClassesNorParticipantsAreReordered() throws Exception {
        String script = resource("/web-viewer/viewer.js");
        String startListPart = script.substring(script.indexOf("--- Startliste ---"));

        assertFalse(startListPart.contains(".sort("),
                "the start list view never sorts; the import order is the order");
        assertTrue(script.contains("/** Klassen in der Reihenfolge ihres ersten Auftretens, Eintraege in Dateireihenfolge. */"),
                "the grouping documents that it preserves the import order");
        assertTrue(script.contains("item.entries.push(entry)"),
                "participants are appended in the order they arrive");
    }

    @Test
    void theViewShowsStartTimeBibNameAndClub() throws Exception {
        String script = resource("/web-viewer/viewer.js");

        assertTrue(script.contains("header: 'Startzeit'"));
        assertTrue(script.contains("header: 'StNr'"));
        assertTrue(script.contains("header: 'Name, Vorname'"),
                "#133: the start list names people as LIVE and Ergebnisse do, as WinLaufen delivers its tables");
        assertTrue(script.contains("header: 'Verein'"));
        assertTrue(script.contains("[entry.lastName, entry.firstName].filter(Boolean).join(' ')"),
                "last name first; a missing name part must not leave a stray separator");
        assertTrue(script.contains("teams && column.header === 'Name, Vorname' ? 'Name' : column.header"),
                "a relay class names its teams under Name, not under Name, Vorname");
    }

    @Test
    void optionalColumnsFollowTheExistingPresentationSettings() throws Exception {
        String script = resource("/web-viewer/viewer.js");

        assertTrue(script.contains("display?.showClub !== false"));
        assertTrue(script.contains("display?.showAssociation !== false"));
        assertTrue(script.contains("display?.showNation === true"),
                "nation stays hidden unless the organiser switched it on, as in the result tables");
        assertFalse(script.contains("showStartListClub"),
                "no second configuration family just for the start list");
    }

    @Test
    void aColumnWithoutAnyValueIsNotShownAtAll() throws Exception {
        String script = resource("/web-viewer/viewer.js");

        assertTrue(script.contains("startListColumns = STARTLIST_FIELDS.filter(field =>"),
                "columns are chosen from the data, so a missing optional field leaves no gap");
    }

    @Test
    void anEmptyStartListSaysSoInsteadOfShowingAnEmptyTable() throws Exception {
        String script = resource("/web-viewer/viewer.js");

        assertTrue(script.contains("'Keine Startliste verfügbar.'"));
        assertTrue(script.contains("startListNav.hidden = total === 0;"),
                "without classes there is nothing to page through");
    }

    @Test
    void participantDataIsWrittenAsTextAndNeverAsMarkup() throws Exception {
        String script = resource("/web-viewer/viewer.js");
        String startListPart = script.substring(script.indexOf("--- Startliste ---"));

        assertTrue(startListPart.contains("item.entries.map(entry => columns.map(column => column.value(entry) || ''))"),
                "the start list hands plain values to the shared table");
        assertTrue(script.contains("cell.textContent = values[column] ?? '';"),
                "the shared table writes every value as text");
        // The property access, not the word: a comment may well name what is deliberately avoided.
        assertFalse(script.contains(".innerHTML"),
                "participant values come from a foreign file and are never parsed as HTML");
        assertTrue(script.contains("node.textContent = text;"), "even the empty-state text is written as text");
    }

    @Test
    void aNewStartListRefreshesTheViewWithoutTouchingTheResultTables() throws Exception {
        String script = resource("/web-viewer/viewer.js");

        assertTrue(script.contains("if (message.type === 'startlist') { receiveStartList(message); return; }"),
                "a start list never runs the result rendering");
        assertTrue(script.contains("startListPublicationRevision = -1;"),
                "a reconnect accepts the start list of the new live-server run");
        assertTrue(script.contains("if (message.publicationRevision < startListPublicationRevision) return;"),
                "a browser never steps back to an older start list");
    }

    private static String resource(String name) throws Exception {
        try (var input = StartListViewerContractTest.class.getResourceAsStream(name)) {
            assertNotNull(input, "missing resource " + name);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("\r\n", "\n")
                    .replace("\r", "\n");
        }
    }

    @Test
    void theStartListIsRedrawnOnlyWhenTheDisplaySettingsReallyChanged() throws Exception {
        String script = resource("/web-viewer/viewer.js");

        assertTrue(script.contains("if (JSON.stringify(display) !== previousDisplay) {\n    renderEvent();\n    if (startListClasses.length) renderStartList();"),
                "a clock telegram must not redraw a table with thousands of rows every second");
        assertEquals(1, occurrences(script, "renderStartList();\nstart();"),
                "the view has a defined state before the first message arrives");
    }

    private static int occurrences(String value, String needle) {
        return (value.length() - value.replace(needle, "").length()) / needle.length();
    }

    /**
     * #189, #199: When the start list publishes heat start times, a heat picker next to the class
     * shows the start times of the chosen heat in the existing column. Only heats with published
     * start times are offered; the live server sends a heat that is not released as {@code ""}, so
     * without any released heat there is no picker and the participants appear without start time.
     * Without a choice the view follows the heat WinLaufen reported last.
     */
    @Test
    void aStartListWithHeatsOffersAHeatPickerInsteadOfMoreColumns() throws Exception {
        String script = resource("/web-viewer/viewer.js");
        String html = resource("/web-viewer/viewer.html");

        assertTrue(html.contains("<label class=\"class-picker round-picker\" for=\"startlist-heat\" hidden>"),
                "hidden until heats are delivered");
        assertTrue(script.contains(".filter(heat => entries.some(entry => entry.heatStartTimes?.[heat]));"),
                "only heats with a published start time are offered");
        assertTrue(script.contains("heatPicker.hidden = total === 0 || startListHeats.length === 0;"));
        assertTrue(script.contains("? (entry.heatStartTimes[shownHeat()] ?? '') : entry.startTime},"),
                "the start time column shows the chosen heat; an entry without heats keeps its time");
        assertTrue(script.contains("return startListHeats.includes(reported) ? reported : (startListHeats[0] ?? 0);"),
                "without a choice the reported heat is shown, else the first offered one");
        assertTrue(script.contains("if (startListHeats.length && startListHeat === null && shownHeat() !== renderedStartListHeat) renderStartList();"),
                "it follows a new heat, and redraws only then");
        assertFalse(script.contains("Startzeit Heat"), "no parallel columns per heat");
        assertFalse(script.substring(script.indexOf("--- Startliste ---")).contains("Techniksprint"),
                "the start list decides by the published data, not by the competition type");
    }

    /**
     * #133, PRODUCT_SPEC §10: with more than one class the start list offers a search over all
     * classes by bib, name and club. It runs in the browser on the delivered entries only.
     */
    @Test
    void theStartListSearchesAllClassesByBibNameAndClub() throws Exception {
        String html = resource("/web-viewer/viewer.html");
        String script = resource("/web-viewer/viewer.js");

        assertTrue(html.contains("<label class=\"search\" for=\"startlist-search\" hidden><span class=\"picker-label\">Suchen</span><input type=\"search\" id=\"startlist-search\""),
                "a labelled search field, hidden until a start list with several classes arrives");
        assertTrue(html.indexOf("id=\"startlist-search\"") < html.indexOf("id=\"startlist-table\""), "the field stands above the table");
        assertTrue(script.contains("searchBox.hidden = total < 2;"), "with one class the table itself is the search");
        assertTrue(script.contains("return words.every(word => bib.startsWith(word) || text.includes(word));"),
                "every word must be found: at the start of the bib or anywhere in name or club");
        assertTrue(script.contains("display?.showClub !== false ? entry.club : ''"),
                "a club the organizer does not show is not searched either");
        assertTrue(script.contains(".normalize('NFD').replace(/[\\u0300-\\u036f]/g, '').toLowerCase()"),
                "case and accents do not matter");
        assertTrue(script.contains("{header: 'Klasse', value: entry => entry.className}"), "each hit names its class");
        assertTrue(script.contains("if (header === 'Klasse') return 'class';"));
        assertTrue(script.contains("if (roles[column] === 'name') return [...all('runner'), ...all('class'), ...all('origin')];"),
                "from level 2 the class of a hit stands below the name, so the bib keeps its column on small phones");
        int from = script.indexOf("function hiddenAt(role, level) {");
        assertFalse(script.substring(from, script.indexOf("\n}", from)).contains("'class'"), "the class of a hit is never moved into the details");
        assertTrue(script.contains("const SEARCH_LIMIT = 100;") && script.contains("shown = hits.slice(0, SEARCH_LIMIT);"),
                "a short query on a large event does not draw thousands of rows");
        assertTrue(script.contains("'Keine Treffer in der Startliste.'"));
        assertEquals(2, occurrences(script, "startListSearch.value = '';\n  renderStartList();"),
                "picking or paging a class leaves the search");
        String search = script.substring(script.indexOf("function renderStartListSearch("), script.indexOf("function webSocketUrl("));
        assertFalse(search.contains("fetch(") || search.contains("socket"), "the search needs no request to the server");
    }
}
