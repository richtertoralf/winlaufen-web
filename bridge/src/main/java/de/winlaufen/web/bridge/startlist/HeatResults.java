package de.winlaufen.web.bridge.startlist;

import de.winlaufen.web.contract.ClassSnapshot;
import de.winlaufen.web.contract.Competition;
import de.winlaufen.web.contract.CompetitionClass;
import de.winlaufen.web.contract.ContractLimits;

import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

/**
 * #199: which heats of the imported start list WinLaufen has delivered results for.
 *
 * <p>A delivered result proves that a heat has taken place, so it is released. The number that
 * comes with a result table, {@code roundOrHeat}, means a heat only for the competition types with
 * heats; for a relay it is the leg, for a standard competition the timing point. A table therefore
 * releases a heat only if the competition type has heats and its class is a class of the start
 * list, so that a start list left over from another competition is not released by foreign
 * results.
 */
public final class HeatResults {

    /** The competition types with heats, as WinLaufen 21.0 sends and stores them (#189). */
    public static final Set<String> HEAT_COMPETITIONS =
            Set.of("Techniksprint", "Alpine Fahrformen", "Target Sprint");

    private HeatResults() {
    }

    /** The heats, from 0, with at least one result row in a class of the start list. */
    public static Set<Integer> heats(Competition competition, CanonicalStartList startList) {
        Set<Integer> heats = new TreeSet<>();
        if (competition == null || competition.type() == null
                || !HEAT_COMPETITIONS.contains(competition.type().strip())
                || startList.heatCount() == 0) {
            return heats;
        }
        Set<String> classes = new HashSet<>();
        startList.entries().forEach(entry -> classes.add(entry.className()));
        for (CompetitionClass item : competition.classes()) {
            if (item.name() == null || !classes.contains(item.name().strip()) || item.rounds() == null) {
                continue;
            }
            for (ClassSnapshot table : item.rounds()) {
                Integer heat = table.roundOrHeat();
                if (heat != null && heat >= 0 && heat < ContractLimits.MAX_HEATS
                        && !table.rows().isEmpty()) {
                    heats.add(heat);
                }
            }
        }
        return heats;
    }
}
