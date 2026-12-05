package de.winlaufen.web.contract;

import java.util.List;

/**
 * The tender data of a competition as entered in WinLaufen under "Ausschreibungsdaten editieren"
 * (#158), passed on unchanged from the competition file.
 *
 * <p>The bridge does not select: everything the file carries is passed on, and a consumer decides
 * what to use. The values are the text as typed in WinLaufen, without validation and without
 * guarantee. A value the operator left empty is {@code ""}; a value the reader could not find in
 * the file is {@code null}. Logos are passed on as file names only, never as a path of the timing
 * computer.
 *
 * @param season          season of the competition file (used by WinLaufen for age classes)
 * @param sport           sport of the competition file, for example {@code Langlauf}
 * @param listHeads       the heads of all lists of the current competition, in WinLaufen's order
 * @param correctnessName "Für die Richtigkeit" of the result list
 * @param receiptDate     "Quittungsdatum" of the entry fee receipts
 * @param officials       card "Kampfgericht"
 * @param technical       card "Technische Daten"
 * @param competitionData card "Wettkampfdaten"
 * @param other           card "Sonstige Daten"
 * @param logos           the six logo slots that carry a file name
 * @param xmlHeader       card "XML-Header"
 * @param fisLive         card "FIS-Live"
 */
public record CompetitionInfo(String season, String sport, List<ListHead> listHeads,
                              String correctnessName, String receiptDate,
                              List<LabeledValue> officials, List<LabeledValue> technical,
                              List<LabeledValue> competitionData, List<LabeledValue> other,
                              List<Logo> logos, XmlHeader xmlHeader, FisLive fisLive) {

    /** Lines per card; WinLaufen offers twelve. */
    public static final int MAX_CARD_LINES = 12;

    /** Logo slots of WinLaufen. */
    public static final List<String> LOGO_SLOTS =
            List.of("header1", "footer1", "header2", "footer2", "resultList", "receipts");

    public CompetitionInfo {
        listHeads = copy(listHeads);
        officials = copy(officials);
        technical = copy(technical);
        competitionData = copy(competitionData);
        other = copy(other);
        logos = copy(logos);
    }

    private static <T> List<T> copy(List<T> values) {
        return values == null ? null : List.copyOf(values);
    }

    /**
     * The head of one list (Meldeliste, Startliste, Ergebnisliste, …).
     *
     * @param list     WinLaufen's list name; for the result list the default name, see
     *                 {@code listName}
     * @param listName the list name as printed ("Listenbezeichnung")
     */
    public record ListHead(String list, String listName, String organizer, String association,
                           String title, String place, String date, String dateLine2) {
    }

    /** One line of a card; both the label and the value can be edited in WinLaufen. */
    public record LabeledValue(String label, String value) {
    }

    /** A logo slot with the file name only. */
    public record Logo(String slot, String fileName) {
    }

    /** The XML header; {@code extra} are the twelve further fields of the card. */
    public record XmlHeader(String sector, String gender, String season, String codex,
                            String nation, String discipline, String category, String day,
                            String month, String year, String eventName, String place,
                            List<String> extra) {

        public XmlHeader {
            extra = extra == null ? null : List.copyOf(extra);
        }
    }

    /** The FIS-Live data; {@code free} are the five unlabelled fields below "Course". */
    public record FisLive(String eventName, String competitionName, String location,
                          String category, String competition, String gender, String course,
                          List<String> free, String distanceKm, String year, String month,
                          String day, String hour, String minute, String weather,
                          String temperatureAir, String wind, String temperatureSnow,
                          String snowCondition, String humidity) {

        public FisLive {
            free = free == null ? null : List.copyOf(free);
        }
    }
}
