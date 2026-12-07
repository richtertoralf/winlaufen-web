package de.winlaufen.web.bridge.startlist;

import de.winlaufen.web.contract.CompetitionInfo;

import java.util.List;
import java.util.Set;

/**
 * A fully parsed and validated start list that has not been adopted yet.
 *
 * <p>It carries no generation: the generation belongs to the adopted stock and is assigned by
 * {@link StartListStore#replace(StartListImport)}. Keeping both apart is what makes a failed
 * import harmless — nothing that was rejected ever received a version.
 *
 * <p>{@code encoding} says how the file was read: {@code UTF-8}, {@code Windows-1252} or
 * {@code XLSX} (#38). It is shown with the import result and not stored.
 *
 * <p>A competition file (#158) also carries {@code competitionInfo}, the tender data, and
 * {@code notes}: plain-language remarks for the operator, for example participants that could
 * not be taken over. Both are absent for an export.
 *
 * <p>{@code recordedHeats} (#199) are the heats, from 0, in which the file carries a recorded start
 * time: in a competition file from the start protocol, in an export as a time with a fraction,
 * which WinLaufen writes only for recorded times. Such a heat has taken place and is released.
 */
public record StartListImport(StartListSource source, String sourceLabel,
                              List<StartListEntry> entries, String encoding,
                              CompetitionInfo competitionInfo, List<String> notes,
                              Set<Integer> recordedHeats) {

    public StartListImport {
        entries = List.copyOf(entries);
        notes = notes == null ? List.of() : List.copyOf(notes);
        recordedHeats = recordedHeats == null ? Set.of() : Set.copyOf(recordedHeats);
        if (entries.isEmpty()) {
            throw new StartListFormatException("Startliste enthält keine Teilnehmer");
        }
    }

    /** Without recorded heats. */
    public StartListImport(StartListSource source, String sourceLabel,
                           List<StartListEntry> entries, String encoding,
                           CompetitionInfo competitionInfo, List<String> notes) {
        this(source, sourceLabel, entries, encoding, competitionInfo, notes, Set.of());
    }

    /** An export: no tender data, no notes. */
    public StartListImport(StartListSource source, String sourceLabel,
                           List<StartListEntry> entries, String encoding) {
        this(source, sourceLabel, entries, encoding, null, List.of());
    }
}
