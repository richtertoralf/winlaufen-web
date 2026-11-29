package de.winlaufen.web.contract;

/**
 * One member of a team entry in a start list, from the numbered column groups of a WinLaufen
 * relay export ({@code Vorname n}, {@code Name n}, {@code Verein n}).
 *
 * <p>{@code position} is the group number n as the export delivers it, starting at 1. It is not
 * compacted: a team whose second group is empty keeps its third member at position 3. Optional
 * values are empty strings, never null.
 */
public record StartListMember(int position, String firstName, String lastName, String club) { }
