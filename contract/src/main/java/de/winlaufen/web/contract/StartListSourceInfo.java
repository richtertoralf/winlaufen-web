package de.winlaufen.web.contract;

/**
 * One imported file a start list is built from (#158).
 *
 * <p>A start list combines at most two files: the last WinLaufen export (CSV, TXT or XLSX) and the
 * last competition file (WTK). {@code source} is the import kind as in
 * {@link StartListEnvelope#source()}, {@code importedAt} the bridge's UTC instant of the import in
 * ISO-8601.
 */
public record StartListSourceInfo(String source, String sourceLabel, String importedAt) {
}
