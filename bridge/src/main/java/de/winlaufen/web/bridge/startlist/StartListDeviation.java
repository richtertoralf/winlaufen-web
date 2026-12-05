package de.winlaufen.web.bridge.startlist;

/**
 * A difference between the last export and the last competition file (#158), shown to the
 * operator in Bridge Control and not published.
 *
 * @param field       the entry field, {@code members}, or {@code entry} for an entry found in only
 *                    one file; then the value of the file that has it is {@code "vorhanden"}
 * @param exportValue the value in the export
 * @param wtkValue    the value in the competition file
 */
public record StartListDeviation(String bib, String field, String exportValue, String wtkValue) {
}
