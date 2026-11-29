package de.winlaufen.web.bridge.output;

/**
 * Runtime connection state of one output target.
 *
 * <p>{@code STALE} means the transport is open but the target stopped confirming snapshots, so it
 * must not be presented to the organiser as healthy. {@code AWAITING_APPROVAL} means the live
 * server answered, but accepts this bridge's key only after the operator approved it (#14).
 */
public enum OutputConnectionState { DISABLED, CONNECTING, CONNECTED, STALE, RETRY_WAIT, AWAITING_APPROVAL }
