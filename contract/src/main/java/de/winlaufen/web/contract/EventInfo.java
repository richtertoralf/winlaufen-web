package de.winlaufen.web.contract;

/**
 * #193: title, place and date of the event, as the public display shows them.
 *
 * <p>The values are text as entered, never parsed; a value that is not set is {@code ""}. Each
 * value names where it came from: {@link #OPERATOR} when the operator entered it in Bridge Control,
 * which takes precedence, {@link #IMPORT_WTK} when it came from the tender data of the imported
 * competition file. The origin of a value that is not set is {@code null}. The bridge resolves
 * both sources; receivers take the result as it is.
 */
public record EventInfo(String title, String place, String date, Origins origins) {

    /** Entered by the operator in Bridge Control. */
    public static final String OPERATOR = "OPERATOR";
    /** From the list head of the imported competition file. */
    public static final String IMPORT_WTK = "IMPORT_WTK";

    /** Origin of each value, {@code null} for a value that is not set. */
    public record Origins(String title, String place, String date) {
    }

    public EventInfo {
        title = title == null ? "" : title;
        place = place == null ? "" : place;
        date = date == null ? "" : date;
        origins = origins == null ? new Origins(null, null, null) : origins;
    }

    /** Whether none of the three values is set. */
    public boolean empty() {
        return title.isEmpty() && place.isEmpty() && date.isEmpty();
    }
}
