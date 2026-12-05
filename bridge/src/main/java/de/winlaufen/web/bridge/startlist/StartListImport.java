package de.winlaufen.web.bridge.startlist;

import de.winlaufen.web.contract.CompetitionInfo;

import java.util.List;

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
 */
public record StartListImport(StartListSource source, String sourceLabel,
                              List<StartListEntry> entries, String encoding,
                              CompetitionInfo competitionInfo, List<String> notes) {

    public StartListImport {
        entries = List.copyOf(entries);
        notes = notes == null ? List.of() : List.copyOf(notes);
        if (entries.isEmpty()) {
            throw new StartListFormatException("Startliste enthält keine Teilnehmer");
        }
    }

    /** An export: no tender data, no notes. */
    public StartListImport(StartListSource source, String sourceLabel,
                           List<StartListEntry> entries, String encoding) {
        this(source, sourceLabel, entries, encoding, null, List.of());
    }
}
