package de.winlaufen.web.bridge.startlist;

/**
 * One change of an import against the previous start list (#158), shown to the operator in
 * Bridge Control as a check and never published.
 *
 * <p>Entries are compared by {@code (className, bib)}. {@code field} is the changed entry field,
 * {@code members} for a team, {@code added} or {@code removed} for an entry that is new or gone;
 * a move to another class therefore reads as removed in the old and added in the new class.
 */
public record StartListChange(String bib, String className, String field, String before,
                              String after) {
}
