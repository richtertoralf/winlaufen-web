package de.winlaufen.web.bridge.startlist;

import java.time.Instant;

/**
 * Which imported file a part of the start list comes from (#158): the file of the entries, or the
 * competition file of the tender data, which survive the import of an export.
 */
public record StartListOrigin(StartListSource source, String sourceLabel, Instant importedAt) {

    public StartListOrigin {
        sourceLabel = sourceLabel == null ? "" : sourceLabel;
    }
}
