package de.winlaufen.web.bridge.startlist;

/**
 * Where a canonical start list came from.
 *
 * <p>{@code IMPORT_CSV} and {@code IMPORT_XLSX} are both a WinLaufen export; {@code IMPORT_WTK} is
 * the WinLaufen competition file (#158). A start list combines at most one export and one
 * competition file, see {@link #isExport()}.
 *
 * <p>The canonical model is deliberately not tied to a file format: once a verified WinLaufen
 * start-list wire format exists, it fills the same {@link CanonicalStartList} through an
 * additional constant here. No such format exists today and none may be invented; see
 * {@code docs/WINLAUFEN_PROTOCOL.md}.
 */
public enum StartListSource {
    IMPORT_CSV,
    IMPORT_XLSX,
    IMPORT_WTK;

    /** Whether this is a WinLaufen export rather than the competition file. */
    public boolean isExport() {
        return this != IMPORT_WTK;
    }
}
