package de.winlaufen.web.contract;

import java.util.List;

/**
 * One competition class. {@code index} is the zero-based position in the class array.
 *
 * <p>{@code snapshot} is the table of the most recent result block of this class, whatever its
 * round. {@code rounds} holds the most recent table of this class for every {@code roundOrHeat}
 * the source delivered, ascending by that value; the source sends one complete table per class
 * and round, and the rounds of one class alternate. {@code null} means the sender did not supply
 * the field — a bridge older than it — and never "no rounds".
 */
public record CompetitionClass(int index, String name, int roundsOrTeamSize, ClassSnapshot snapshot,
                               List<ClassSnapshot> rounds) {

    public CompetitionClass {
        rounds = rounds == null ? null : List.copyOf(rounds);
    }

    /** A class without round tables, as an older bridge sends it. */
    public CompetitionClass(int index, String name, int roundsOrTeamSize, ClassSnapshot snapshot) {
        this(index, name, roundsOrTeamSize, snapshot, null);
    }
}
