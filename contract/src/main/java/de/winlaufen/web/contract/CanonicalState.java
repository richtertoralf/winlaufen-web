package de.winlaufen.web.contract;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Output-neutral competition state. Wire values are carried through without correction.
 *
 * <p>{@code clock} is the WinLaufen competition time, never a local clock: no stage of the chain
 * produces, advances or interpolates it. {@code null} means WinLaufen delivers no time: none yet,
 * or none for longer than four seconds (#115). It says nothing about the connection.
 *
 * <p>{@code clockSample} is the bridge's measurement of the telegram that last delivered a clock —
 * every telegram, including one repeating the current value. The competition time alone cannot say
 * whether telegrams are still arriving, because a standing value is a legitimate state; the sample
 * can. {@code null} means no current clock: none processed on this stream yet, or none for longer
 * than four seconds (#115).
 *
 * <p>A {@code null} {@code competition} means "not yet received from the source", not "the source
 * reports nothing". An authoritative empty standing is a real {@link Competition} whose classes
 * carry no rows. Consumers that keep a last known copy rely on this difference.
 *
 * <p>{@code competitionCleared} (#166) is the operator's statement "a new competition starts": the
 * competition is {@code null} because it was cleared in Bridge Control, not because nothing has
 * arrived yet. A receiver that otherwise keeps its last known competition adopts the empty one.
 * The bridge carries it in every snapshot from the reset until the first result block, so a live
 * server that connects later still learns it. It is written only when set: without it the wire
 * format is the one older live servers read.
 */
public record CanonicalState(SourceHealth sourceHealth, String clock, Competition competition,
                             CurrentFinish currentFinish, String message, ClockSample clockSample,
                             FinishHistory finishHistory,
                             @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean competitionCleared) {

    public CanonicalState(SourceHealth health, String clock, Competition competition,
                          CurrentFinish finish, String message, ClockSample sample,
                          FinishHistory finishHistory) {
        this(health, clock, competition, finish, message, sample, finishHistory, false);
    }

    public CanonicalState(SourceHealth health, String clock, Competition competition,
                          CurrentFinish finish, String message, ClockSample sample) {
        this(health, clock, competition, finish, message, sample, null);
    }

    /**
     * A state without a clock measurement. Every stage that copies a state forward must pass the
     * existing sample explicitly instead — losing it would make a running source look as if it had
     * never delivered a telegram.
     */
    public CanonicalState(SourceHealth sourceHealth, String clock, Competition competition,
                          CurrentFinish currentFinish, String message) {
        this(sourceHealth, clock, competition, currentFinish, message, null);
    }

    public static CanonicalState empty() {
        return new CanonicalState(SourceHealth.DISCONNECTED, null, null, null, null, null);
    }
}
