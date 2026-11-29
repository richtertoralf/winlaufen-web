package de.winlaufen.web.bridge.source.winlaufen;

import java.time.Instant;

/**
 * Why the WinLaufen source is in its state, for Bridge Control and {@code winlaufen-web --status}
 * (#22). Purely local diagnosis: it is never sent to the live server or its readers.
 *
 * @param reason             why there is no connection or no data, in the operator's language;
 *                           {@code null} while data arrives or no host is configured
 * @param lastDataAt         when the source last delivered a valid object, or {@code null}
 * @param reconnects         connections re-established since the bridge started
 * @param rejectedLastMinute application objects discarded in the last 60 seconds; the connection
 *                           stays up, so this is a hint, not a state
 */
public record SourceDiagnostics(String reason, Instant lastDataAt, int reconnects, int rejectedLastMinute) {
    public static SourceDiagnostics none() {
        return new SourceDiagnostics(null, null, 0, 0);
    }
}
