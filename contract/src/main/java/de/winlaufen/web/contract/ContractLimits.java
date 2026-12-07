package de.winlaufen.web.contract;

/**
 * Structural resource limits of the versioned bridge/live-server contract.
 *
 * <p>These are defensive transport limits, not competition plausibility rules. Every source
 * adapter must reject wire data that exceeds them at its own entry boundary, so that the
 * canonical state can never hold a value that is afterwards unpublishable.
 */
public final class ContractLimits {
    /** Maximum encoded length of one snapshot envelope. */
    public static final int MAX_JSON_CHARS = 8_000_000;

    /**
     * Maximum accepted ingest WebSocket message size in bytes. Two bytes per contract character
     * covers Latin-1 supplement text (German umlauts) without truncating a valid snapshot.
     */
    public static final int MAX_INGEST_MESSAGE_BYTES = 2 * MAX_JSON_CHARS;

    /** Browser connections are read-only; they never need to send an application payload. */
    public static final int MAX_BROWSER_MESSAGE_BYTES = 4_096;

    /** Maximum encoded length of one ACK envelope. */
    public static final int MAX_ACK_CHARS = 4_096;

    public static final int MAX_CLASSES = 1_000;
    public static final int MAX_ROWS = 10_000;

    /**
     * Maximum participants in one start list, for the import and for the wire alike.
     *
     * <p>One number on purpose. A list the bridge accepts must always be publishable, otherwise an
     * import would succeed while the transport could never deliver it. With markedly longer
     * names and clubs than the observed exports have, four heat start times (#189) and every
     * field in {@code computed}, an entry costs about 450 encoded characters, so this bound stays
     * near half of {@link #MAX_JSON_CHARS}. WinLaufen accepts at most 2 000 participants per
     * competition (manual 21.0, "Kapazität"); the largest real export seen so far has about
     * 3 140 entries. Lowered from 20 000 for #189.
     */
    public static final int MAX_START_LIST_ENTRIES = 10_000;

    /** Maximum length of one start-list value, again the bound the import already applies. */
    public static final int MAX_START_LIST_VALUE_CHARS = 1_024;

    /**
     * Maximum members of one team entry, and so the highest member position. A defensive bound,
     * not a competition rule: the observed relay exports have four column groups.
     */
    public static final int MAX_TEAM_MEMBERS = 10;

    /**
     * Maximum start times per heat of one entry (#189): WinLaufen runs a technique sprint in up to
     * four heats, and its export has exactly the columns {@code Startzeit Heat 1} to {@code 4}.
     */
    public static final int MAX_HEATS = 4;
    public static final int MAX_HEADERS = 256;
    public static final int MAX_CELL_CHARS = 65_536;
    public static final int MAX_NAME_CHARS = 4_096;
    public static final int MAX_MESSAGE_CHARS = 65_536;
    public static final int MAX_IDENTIFIER_CHARS = 256;

    private ContractLimits() { }
}
