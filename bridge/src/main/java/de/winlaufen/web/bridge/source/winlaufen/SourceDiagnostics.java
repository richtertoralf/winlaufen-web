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
 * @param recording          file name of the running recording of the stream (#26), or {@code null}
 * @param recordingProblem   why the last recording ended early or could not start, or {@code null}
 * @param recordingDirectory where recordings are written, or {@code null} where none is ever written
 */
public record SourceDiagnostics(String reason, Instant lastDataAt, int reconnects, int rejectedLastMinute,
                                String recording, String recordingProblem, String recordingDirectory) {
    public SourceDiagnostics(String reason, Instant lastDataAt, int reconnects, int rejectedLastMinute) {
        this(reason, lastDataAt, reconnects, rejectedLastMinute, null, null, null);
    }

    public static SourceDiagnostics none() {
        return new SourceDiagnostics(null, null, 0, 0);
    }
}
