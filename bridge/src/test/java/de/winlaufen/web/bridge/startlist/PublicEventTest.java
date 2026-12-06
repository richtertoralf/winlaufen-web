package de.winlaufen.web.bridge.startlist;

import de.winlaufen.web.contract.CompetitionInfo;
import de.winlaufen.web.contract.EventInfo;
import de.winlaufen.web.contract.PresentationConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** #193: the event the public display shows, from the operator's entries and the competition file. */
class PublicEventTest {

    private static CompetitionInfo file(CompetitionInfo.ListHead... heads) {
        return new CompetitionInfo("2032", "Langlauf", List.of(heads), "", "", List.of(), List.of(),
                List.of(), List.of(), List.of(), null, null);
    }

    private static CompetitionInfo.ListHead head(String list, String title, String place, String date) {
        return new CompetitionInfo.ListHead(list, list, "SV Beispiel", "SVS", title, place, date, "");
    }

    @Test
    void anOperatorEntryGoesBeforeTheFileValueByValue() {
        PresentationConfig configured = PresentationConfig.defaults()
                .withEvent(PublicEvent.operator("Vereinsmeisterschaft", "", ""));
        EventInfo event = PublicEvent.published(configured,
                file(head("Ergebnisliste", "Beispiellauf", "Musterberg", "21.11.2031"))).event();

        assertEquals("Vereinsmeisterschaft", event.title());
        assertEquals("Musterberg", event.place());
        assertEquals("21.11.2031", event.date());
        assertEquals(new EventInfo.Origins(EventInfo.OPERATOR, EventInfo.IMPORT_WTK, EventInfo.IMPORT_WTK),
                event.origins());
    }

    @Test
    void theFileValuesComeFromTheResultListHeadElseFromTheStartList() {
        EventInfo fromResults = PublicEvent.fromFile(file(head("Startliste", "Startliste-Titel", "", ""),
                head("Ergebnisliste", "Ergebnis-Titel", "Musterberg", "")));
        assertEquals("Ergebnis-Titel", fromResults.title());

        EventInfo fromStartList = PublicEvent.fromFile(file(head("Ergebnisliste", "", "", ""),
                head("Startliste", "Startliste-Titel", "Musterberg", "21.11.2031")));
        assertEquals("Startliste-Titel", fromStartList.title());
        assertEquals(new EventInfo.Origins(EventInfo.IMPORT_WTK, EventInfo.IMPORT_WTK, EventInfo.IMPORT_WTK),
                fromStartList.origins());

        assertNull(PublicEvent.fromFile(file(head("Meldeliste", "Nur Meldeliste", "", ""))),
                "other lists are not the event");
        assertNull(PublicEvent.fromFile(null));
    }

    /** WinLaufen keeps blanks at the edges (#177); a title of blanks only is no title. */
    @Test
    void theFileValuesAreTrimmedLikeTheOperatorsEntries() {
        EventInfo event = PublicEvent.fromFile(file(head("Ergebnisliste", "  Beispiellauf ", "   ", "21.11.2031 ")));
        assertEquals("Beispiellauf", event.title());
        assertEquals("", event.place());
        assertEquals("21.11.2031", event.date());
        assertNull(event.origins().place(), "a place of blanks only is not set");

        assertNull(PublicEvent.fromFile(file(head("Ergebnisliste", "   ", " ", ""))),
                "blanks only: no event and no empty line above the tabs");
    }

    @Test
    void withoutAnyValueThePresentationHasNoEvent() {
        assertNull(PublicEvent.published(PresentationConfig.defaults(), null).event());
        assertNull(PublicEvent.published(PresentationConfig.defaults(),
                file(head("Ergebnisliste", "", "", ""))).event());
    }

    @Test
    void withoutACompetitionFileTheOperatorEntriesStandAlone() {
        PresentationConfig configured = PresentationConfig.defaults()
                .withEvent(PublicEvent.operator(" Stadtlauf ", "Musterberg", ""));
        EventInfo event = PublicEvent.published(configured, null).event();

        assertEquals("Stadtlauf", event.title(), "entries are trimmed");
        assertEquals("", event.date());
        assertEquals(new EventInfo.Origins(EventInfo.OPERATOR, EventInfo.OPERATOR, null), event.origins());
        assertNull(PublicEvent.operator(" ", "", null), "empty entries mean: no operator event");
    }
}
