package de.winlaufen.web.bridge.startlist.wtk;

import de.winlaufen.web.contract.CompetitionInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the tender data ("Ausschreibungsdaten editieren") of the current competition from a
 * competition file (#158), unchanged and complete.
 *
 * <p>A value the operator left empty is {@code ""}; WinLaufen does not store unfilled general
 * values at all, which reads the same. {@code null} stands only for a value whose position does
 * not exist in the file, as in files of older WinLaufen versions. Logos keep only their file
 * name: the path belongs to the timing computer and may show its user name.
 */
final class WtkCompetitionInfo {

    /** WinLaufen's lists in the order of the file. */
    private static final List<String> LISTS = List.of("Meldeliste", "Startliste", "Ergebnisliste",
            "Pokal-Wertung", "Vereins-Pokal-Wertung", "220-Punkte-Wertung",
            "Schießfehlerauswertung");

    private static final int RESULT_LIST = 2;

    /** Header positions of the logo slots, in the order of {@link CompetitionInfo#LOGO_SLOTS}. */
    private static final int[] LOGO_POSITIONS = {11, 12, 24, 25, 22, 29};

    private static final int XML_HEADER = 21;
    private static final int RECEIPT_DATE = 23;
    private static final int FIS_LIVE = 35;

    private WtkCompetitionInfo() {
    }

    static CompetitionInfo read(WtkFile file) {
        List<Object> header = file.header();
        List<Object> heads = file.listHeads(file.currentCompetition());
        List<Object> result = WtkFile.list(WtkFile.at(heads, RESULT_LIST));
        return new CompetitionInfo(
                value(header, 4),
                value(header, 5),
                listHeads(heads),
                first(WtkFile.at(result, 9), result.size() > 9),
                first(WtkFile.at(header, RECEIPT_DATE), header.size() > RECEIPT_DATE),
                card(result, 3, 4),
                card(result, 5, 6),
                card(result, 10, 11),
                card(result, 12, 13),
                logos(header),
                xmlHeader(WtkFile.at(header, XML_HEADER)),
                fisLive(WtkFile.at(header, FIS_LIVE)));
    }

    private static List<CompetitionInfo.ListHead> listHeads(List<Object> heads) {
        List<CompetitionInfo.ListHead> result = new ArrayList<>();
        for (int index = 0; index < heads.size(); index++) {
            List<Object> head = WtkFile.list(heads.get(index));
            List<Object> organizer = WtkFile.list(WtkFile.at(head, 0));
            List<Object> event = WtkFile.list(WtkFile.at(head, 1));
            String list = index < LISTS.size() ? LISTS.get(index) : "Liste " + (index + 1);
            result.add(new CompetitionInfo.ListHead(list,
                    WtkFile.text(WtkFile.list(WtkFile.at(head, 2)), 0),
                    WtkFile.text(organizer, 0), WtkFile.text(organizer, 1),
                    WtkFile.text(event, 0), WtkFile.text(event, 1), WtkFile.text(event, 2),
                    WtkFile.text(event, 3)));
        }
        return result;
    }

    /** One card: labels and values side by side; a line with neither is left out. */
    private static List<CompetitionInfo.LabeledValue> card(List<Object> head, int labels,
                                                           int values) {
        List<Object> left = WtkFile.list(WtkFile.at(head, labels));
        List<Object> right = WtkFile.list(WtkFile.at(head, values));
        List<CompetitionInfo.LabeledValue> lines = new ArrayList<>();
        int count = Math.min(Math.max(left.size(), right.size()), CompetitionInfo.MAX_CARD_LINES);
        for (int index = 0; index < count; index++) {
            String label = WtkFile.text(left, index);
            String value = WtkFile.text(right, index);
            if (!label.isBlank() || !value.isBlank()) {
                lines.add(new CompetitionInfo.LabeledValue(label, value));
            }
        }
        return lines;
    }

    private static List<CompetitionInfo.Logo> logos(List<Object> header) {
        List<CompetitionInfo.Logo> logos = new ArrayList<>();
        for (int slot = 0; slot < LOGO_POSITIONS.length; slot++) {
            String path = WtkFile.text(header, LOGO_POSITIONS[slot]).strip();
            String name = path.substring(Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\')) + 1);
            if (!name.isEmpty()) {
                logos.add(new CompetitionInfo.Logo(CompetitionInfo.LOGO_SLOTS.get(slot), name));
            }
        }
        return logos;
    }

    private static CompetitionInfo.XmlHeader xmlHeader(Object value) {
        if (value == null) {
            return null;
        }
        List<Object> v = WtkFile.list(value);
        List<String> extra = new ArrayList<>();
        for (int index = 12; index < Math.min(v.size(), 24); index++) {
            extra.add(WtkFile.text(v, index));
        }
        return new CompetitionInfo.XmlHeader(value(v, 0), value(v, 1), value(v, 2), value(v, 3),
                value(v, 4), value(v, 5), value(v, 6), value(v, 7), value(v, 8), value(v, 9),
                value(v, 10), value(v, 11), v.size() > 12 ? extra : null);
    }

    private static CompetitionInfo.FisLive fisLive(Object value) {
        if (value == null) {
            return null;
        }
        List<Object> v = WtkFile.list(value);
        List<String> free = new ArrayList<>();
        for (int index = 7; index < Math.min(v.size(), 12); index++) {
            free.add(WtkFile.text(v, index));
        }
        return new CompetitionInfo.FisLive(value(v, 0), value(v, 1), value(v, 2), value(v, 3),
                value(v, 4), value(v, 5), value(v, 6), v.size() > 7 ? free : null, value(v, 12),
                value(v, 13), value(v, 14), value(v, 15), value(v, 16), value(v, 17), value(v, 18),
                value(v, 19), value(v, 20), value(v, 21), value(v, 22), value(v, 23));
    }

    /** The text at a position; {@code null} if the position does not exist. */
    private static String value(List<Object> values, int index) {
        return index < values.size() ? WtkFile.text(values, index) : null;
    }

    /** The first element of a one-element list; {@code null} if the position does not exist. */
    private static String first(Object value, boolean exists) {
        return exists ? WtkFile.text(WtkFile.list(value), 0) : null;
    }
}
