package de.winlaufen.web.contract;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Organiser presentation choices. Owned by the bridge, published as part of every snapshot.
 *
 * <p>{@code event} (#193): the event as the public display shows it, resolved by the bridge from the
 * operator's entries and the competition file. It is absent when none of its values is set, so a
 * presentation without an event keeps the earlier wire format.
 */
public record PresentationConfig(boolean showClub, boolean showAssociation, boolean showNation,
                                 boolean showShooting, boolean showPublicMessages,
                                 @JsonInclude(JsonInclude.Include.NON_NULL) EventInfo event) {

    public PresentationConfig {
        event = event == null || event.empty() ? null : event;
    }

    /** Presentation choices without an event. */
    public PresentationConfig(boolean showClub, boolean showAssociation, boolean showNation,
                              boolean showShooting, boolean showPublicMessages) {
        this(showClub, showAssociation, showNation, showShooting, showPublicMessages, null);
    }

    public static PresentationConfig defaults() {
        return new PresentationConfig(true, true, false, true, false);
    }

    /** The same choices with another event; {@code null} or an empty event removes it. */
    public PresentationConfig withEvent(EventInfo value) {
        return new PresentationConfig(showClub, showAssociation, showNation, showShooting,
                showPublicMessages, value);
    }
}
