package de.winlaufen.web.bridge.startlist;

import de.winlaufen.web.contract.CompetitionInfo;
import de.winlaufen.web.contract.EventInfo;
import de.winlaufen.web.contract.PresentationConfig;

import java.util.List;

/**
 * #193: the event the public display shows, resolved from the operator's entries and the
 * competition file.
 *
 * <p>The organiser configuration keeps only what the operator entered in Bridge Control. Before a
 * presentation is published, each value the operator left empty is taken from the list head
 * "Ergebnisliste" of the imported competition file, or from "Startliste" if that one carries none of
 * the three values. Text stays as entered; nothing is parsed or completed.
 */
public final class PublicEvent {

    /** The list heads in the order the event is taken from them. */
    static final List<String> FILE_LISTS = List.of("Ergebnisliste", "Startliste");

    private PublicEvent() {
    }

    /** The presentation to publish: the configured choices with the resolved event. */
    public static PresentationConfig published(PresentationConfig configured, CompetitionInfo info) {
        EventInfo operator = configured.event();
        EventInfo file = fromFile(info);
        return configured.withEvent(new EventInfo(
                pick(operator == null ? "" : operator.title(), file == null ? "" : file.title()),
                pick(operator == null ? "" : operator.place(), file == null ? "" : file.place()),
                pick(operator == null ? "" : operator.date(), file == null ? "" : file.date()),
                new EventInfo.Origins(
                        origin(operator == null ? "" : operator.title(), file == null ? "" : file.title()),
                        origin(operator == null ? "" : operator.place(), file == null ? "" : file.place()),
                        origin(operator == null ? "" : operator.date(), file == null ? "" : file.date()))));
    }

    /**
     * The values of the competition file, trimmed like the operator's entries; {@code null} if it
     * carries none. WinLaufen keeps blanks at the edges (#177), and a title of blanks only must
     * not produce an empty line above the tabs.
     */
    public static EventInfo fromFile(CompetitionInfo info) {
        if (info == null || info.listHeads() == null) {
            return null;
        }
        for (String list : FILE_LISTS) {
            for (CompetitionInfo.ListHead head : info.listHeads()) {
                if (!list.equals(head.list())) {
                    continue;
                }
                String title = trim(head.title());
                String place = trim(head.place());
                String date = trim(head.date());
                EventInfo event = new EventInfo(title, place, date,
                        new EventInfo.Origins(origin("", title), origin("", place), origin("", date)));
                if (!event.empty()) {
                    return event;
                }
            }
        }
        return null;
    }

    /** The operator's entries, each value trimmed; {@code null} if none is set. */
    public static EventInfo operator(String title, String place, String date) {
        String t = trim(title);
        String p = trim(place);
        String d = trim(date);
        EventInfo event = new EventInfo(t, p, d, new EventInfo.Origins(origin(t, ""), origin(p, ""),
                origin(d, "")));
        return event.empty() ? null : event;
    }

    private static String pick(String operator, String file) {
        return operator.isEmpty() ? file : operator;
    }

    private static String origin(String operator, String file) {
        if (!operator.isEmpty()) {
            return EventInfo.OPERATOR;
        }
        return file == null || file.isEmpty() ? null : EventInfo.IMPORT_WTK;
    }

    private static String trim(String value) {
        return value == null ? "" : value.strip();
    }
}
