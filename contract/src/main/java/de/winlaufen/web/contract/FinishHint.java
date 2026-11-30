package de.winlaufen.web.contract;

import java.util.List;

/**
 * One finish hint of a result block and its addressed row, not a derived sporting event.
 *
 * <p>{@code roundOrHeat} is the unchanged value of the same result block. It does not say whether
 * the hint is a finish or a lap passage. {@code null} means the sender did not supply it.
 *
 * <p>{@code origin} says where the hint comes from (#104). {@link #POINTER}: the row WinLaufen
 * points to, one per block, unchanged. {@link #TABLE_NEW}: a start number that was missing in the
 * previous table of the same class and round, observed by the bridge because WinLaufen can merge
 * two confirmations into one block; it makes no statement about order. {@code null} means an
 * older bridge, whose hints are all pointers.
 */
public record FinishHint(long sequence, long sourceRevision, int classIndex, String className,
                         int rowIndex, List<String> headers, List<String> row, Integer roundOrHeat,
                         String origin) {
    public static final String POINTER = "pointer";
    public static final String TABLE_NEW = "table_new";

    public FinishHint {
        headers = List.copyOf(headers);
        row = List.copyOf(row);
    }

    /** A hint without an origin, as a bridge before #104 sends it. */
    public FinishHint(long sequence, long sourceRevision, int classIndex, String className,
                      int rowIndex, List<String> headers, List<String> row, Integer roundOrHeat) {
        this(sequence, sourceRevision, classIndex, className, rowIndex, headers, row, roundOrHeat, null);
    }

    /** A hint without a supplied round, as an older bridge sends it. */
    public FinishHint(long sequence, long sourceRevision, int classIndex, String className,
                      int rowIndex, List<String> headers, List<String> row) {
        this(sequence, sourceRevision, classIndex, className, rowIndex, headers, row, null, null);
    }
}
