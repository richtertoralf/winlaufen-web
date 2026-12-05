package de.winlaufen.web.contract;

/**
 * One imported file a start list is built from (#158).
 *
 * <p>The first source is the file of the entries, the last import. If the tender data come from an
 * earlier competition file (WTK), it follows as the second; an export replaces the entries but
 * not the tender data. {@code source} is the import kind as in {@link StartListEnvelope#source()},
 * {@code importedAt} the bridge's UTC instant of the import in ISO-8601.
 */
public record StartListSourceInfo(String source, String sourceLabel, String importedAt) {
}
