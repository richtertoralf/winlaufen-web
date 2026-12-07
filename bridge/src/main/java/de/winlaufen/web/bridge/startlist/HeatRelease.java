package de.winlaufen.web.bridge.startlist;

import de.winlaufen.web.contract.ContractLimits;

import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;

/**
 * Which heats of a start list with heat start times may be published (#199).
 *
 * <p>WinLaufen fills every heat with start times, unused ones with its factory defaults, and stores
 * no number of heats. A start list with heat start times is therefore ambiguous, and only released
 * heats reach the live server: their start times are published, the others are sent as {@code ""}.
 * Participants, bibs and classes are published regardless.
 *
 * <p>A heat counts as released when any of these holds, heats counted from 0 like
 * {@code roundOrHeat}:
 *
 * <ul>
 *   <li>{@code manual}: the operator released it in Bridge Control;</li>
 *   <li>{@code results}: WinLaufen delivered results for it;</li>
 *   <li>{@code recorded}: the imported file carries a recorded start time in it.</li>
 * </ul>
 *
 * <p>{@code manual} and {@code results} survive the import of an export and end with the import of
 * a competition file or "Neuer Wettkampf"; heats with results in the current state are then released
 * again. {@code recorded} belongs to the imported file and is replaced with it. Factory defaults are never
 * used to guess a heat.
 */
public record HeatRelease(Set<Integer> manual, Set<Integer> results, Set<Integer> recorded) {

    /** Nothing released. */
    public static final HeatRelease NONE = new HeatRelease(Set.of(), Set.of(), Set.of());

    public HeatRelease {
        manual = checked(manual);
        results = checked(results);
        recorded = checked(recorded);
    }

    /** All released heats, ascending. */
    public Set<Integer> released() {
        Set<Integer> all = new TreeSet<>(manual);
        all.addAll(results);
        all.addAll(recorded);
        return Set.copyOf(all);
    }

    public boolean isReleased(int heat) {
        return manual.contains(heat) || results.contains(heat) || recorded.contains(heat);
    }

    public HeatRelease withManual(Collection<Integer> heats) {
        return new HeatRelease(Set.copyOf(heats), results, recorded);
    }

    /** The heats with results added; this instance if they add nothing. */
    public HeatRelease withResults(Collection<Integer> heats) {
        if (results.containsAll(heats)) {
            return this;
        }
        Set<Integer> all = new TreeSet<>(results);
        all.addAll(heats);
        return new HeatRelease(manual, all, recorded);
    }

    public HeatRelease withRecorded(Collection<Integer> heats) {
        return new HeatRelease(manual, results, Set.copyOf(heats));
    }

    private static Set<Integer> checked(Collection<Integer> heats) {
        if (heats == null) {
            return Set.of();
        }
        for (Integer heat : heats) {
            if (heat == null || heat < 0 || heat >= ContractLimits.MAX_HEATS) {
                throw new IllegalArgumentException("Ungültiger Heat: " + heat);
            }
        }
        return Set.copyOf(new TreeSet<>(heats));
    }
}
