package de.winlaufen.web.bridge.startlist;

import de.winlaufen.web.contract.CompetitionInfo;

import java.time.Instant;
import java.util.List;

/**
 * One imported file a start list is built from (#158): the last WinLaufen export or the last
 * competition file, as the bridge read it.
 *
 * <p>The bridge keeps both kinds separately and builds the published start list from them after
 * every import and after every restart. That way a newer export replaces only the older export,
 * and the values of the competition file it had overridden apply again.
 *
 * @param competitionInfo the tender data; only a competition file carries them
 */
public record StartListFile(StartListSource source, String sourceLabel, Instant importedAt,
                            List<StartListEntry> entries, CompetitionInfo competitionInfo) {

    public StartListFile {
        sourceLabel = sourceLabel == null ? "" : sourceLabel;
        entries = List.copyOf(entries);
    }

    static StartListFile of(StartListImport parsed, Instant importedAt) {
        return new StartListFile(parsed.source(), parsed.sourceLabel(), importedAt,
                parsed.entries(), parsed.competitionInfo());
    }

    /** Whether this file is a WinLaufen export rather than the competition file. */
    public boolean isExport() {
        return source.isExport();
    }
}
