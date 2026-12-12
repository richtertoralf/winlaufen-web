package de.winlaufen.web.bridge.control;

import de.winlaufen.web.contract.BridgeKey;

import de.winlaufen.web.bridge.config.BridgeConfig;
import de.winlaufen.web.bridge.config.EndpointPolicy;
import de.winlaufen.web.bridge.config.OutputTargetConfig;
import de.winlaufen.web.bridge.output.OutputTargetRuntime;
import de.winlaufen.web.bridge.startlist.CanonicalStartList;
import de.winlaufen.web.bridge.startlist.StartListChange;
import de.winlaufen.web.bridge.startlist.StartListChanges;
import de.winlaufen.web.bridge.startlist.PublicEvent;
import de.winlaufen.web.bridge.startlist.StartListOrigin;
import de.winlaufen.web.bridge.startlist.StartListEntry;
import de.winlaufen.web.bridge.state.CanonicalSnapshot;
import de.winlaufen.web.contract.CompetitionTimeZoneSource;
import de.winlaufen.web.contract.ContractJson;
import de.winlaufen.web.contract.EventInfo;
import de.winlaufen.web.contract.PresentationConfig;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import de.winlaufen.web.bridge.source.winlaufen.ProtocolVariant;
import de.winlaufen.web.bridge.source.winlaufen.SourceDiagnostics;

/**
 * JSON views of the Bridge Control API.
 *
 * <p>Encoding is delegated to the contract codec instead of a separate hand-written escaper, so
 * control characters in values such as {@code lastError} cannot produce invalid JSON.
 *
 * <p>Target secrets are never part of any view; only {@code secretConfigured} and the short
 * {@code keyId} are exposed. The id is derived from the key's hash, so the operator can match it
 * with a waiting request at the live server; it is no usable key. The transport warning is
 * produced here from the backend policy, so Bridge Control renders it instead of deciding
 * security questions in JavaScript.
 */
public final class BridgeControlJson {

    private BridgeControlJson() { }

    public record TargetView(String id, String type, boolean enabled, String endpoint,
                             String channelId, boolean secretConfigured,
                             String transportWarning, String keyId) { }

    /**
     * {@code competitionTimeZone}: the configured zone, {@code null} when none is configured.
     * {@code sourceRecording}: whether the WinLaufen stream is recorded (#26).
     */
    public record ConfigView(String sourceType, String sourceHost, int sourcePort,
                             List<TargetView> targets, PresentationConfig presentation,
                             String competitionTimeZone, boolean sourceRecording, Revisions revisions) { }

    /**
     * #229: a short fingerprint of each section as Bridge Control shows it. Every open page reads
     * them from the status and reloads a section that was saved elsewhere; with a save it sends the
     * one it showed, and the bridge refuses the save if the section changed in the meantime.
     * Computed from the public view, so a fingerprint says nothing about a secret, and the same
     * configuration gives the same fingerprints after a restart.
     */
    public record Revisions(String source, String outputs, String presentation, String event) {
        /** The fingerprint of a save scope, {@code null} for "all" and unknown scopes. */
        public String of(String scope) {
            return switch (scope) {
                case "source" -> source;
                case "outputs" -> outputs;
                case "presentation" -> presentation;
                case "event" -> event;
                default -> null;
            };
        }
    }

    public record OutputView(String targetId, String state, long lastAckedSourceRevision,
                             int retryAttempt, String lastError, String lastAckAt) { }

    /** Local diagnosis of the WinLaufen source (#22); see {@link SourceDiagnostics}. */
    public record SourceDiagnosticsView(String reason, String lastDataAt, int reconnects,
                                        int rejectedLastMinute, String recording, String recordingProblem,
                                        String recordingDirectory) { }

    /**
     * The imported start list at a glance. {@code generation == 0} means none was imported yet;
     * that is the same distinction {@link CanonicalStartList#isPresent()} makes, so the surface
     * never has to guess from an empty participant count.
     *
     * <p>{@code classCount} is derived from the entries on the way out and is deliberately not
     * part of the stored model.
     *
     * <p>{@code heats} (#199) is the number of heats the start list has start times for, 0 without
     * heats; then {@code release} is {@code null}. Otherwise it says which heats, from 0, are
     * released and why.
     */
    public record StartListView(long generation, String source, String sourceLabel,
                                int entryCount, int classCount, String importedAt,
                                CompetitionInfoView competitionInfo, int changeCount,
                                int emptiedStartTimes, List<StartListChange> changes,
                                int heats, HeatReleaseView release) { }

    /** #199: the released heats, from 0, by the operator, by results and by recorded starts. */
    public record HeatReleaseView(List<Integer> manual, List<Integer> results, List<Integer> recorded) { }

    /**
     * #158: where the tender data come from; {@code importedAt} in ISO-8601 UTC. {@code event}
     * (#193): title, place and date from the file, {@code null} if it carries none; Bridge Control
     * shows them next to the operator's fields.
     */
    public record CompetitionInfoView(String sourceLabel, String importedAt, EventInfo event) { }

    /** Changes listed in the status; the count says how many there are in all. */
    static final int MAX_CHANGES_SHOWN = 100;

    public record StatusView(long sourceRevision, String sourceHealth, String clock,
                             List<OutputView> outputs, StartListView startList,
                             TimeZoneView competitionTimeZone, List<String> notices,
                             ProtocolVariant protocolVariant, String protocolWarning,
                             SourceDiagnosticsView sourceDiagnostics, String platform,
                             ResultAddresses.View resultAddresses, UpdateCheck.View update,
                             Revisions configRevisions) { }

    /**
     * The zone the bridge actually reads the competition time in, and where it came from.
     *
     * <p>Without configuration this is Sprecher-Web's own default for WinLaufen, which is the
     * normal case and needs no action. A mistyped {@code competition.timezone} lands in the same
     * place, and then {@code notices} names the unusable value.
     */
    public record TimeZoneView(String zone, String source) { }

    public record ErrorView(String error) { }

    public static String config(BridgeConfig config) {
        return ContractJson.write(new ConfigView("WINLAUFEN", config.sourceHost(),
                BridgeConfig.WINLAUFEN_PORT, views(config), config.presentation(),
                config.competitionTimeZone(), config.sourceRecording(), revisions(config)));
    }

    /** #229: the fingerprints of the four sections Bridge Control saves on their own. */
    public static Revisions revisions(BridgeConfig config) {
        PresentationConfig shown = config.presentation();
        return new Revisions(
                // #26: only a switched-on recording enters, so earlier fingerprints stay valid.
                fingerprint(config.sourceHost() + "\n" + config.competitionTimeZone()
                        + (config.sourceRecording() ? "\nrecording" : "")),
                fingerprint(ContractJson.write(views(config))),
                fingerprint(shown.showClub() + "," + shown.showAssociation() + "," + shown.showNation() + ","
                        + shown.showShooting() + "," + shown.showPublicMessages()),
                fingerprint(ContractJson.write(shown.event())));
    }

    private static String fingerprint(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 8);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /** The same views the API returns, so the bridge log cannot disagree with the surface. */
    public static List<TargetView> views(BridgeConfig config) {
        return config.targets().stream()
                .map(BridgeControlJson::view)
                .toList();
    }

    public static String status(CanonicalSnapshot snapshot, List<OutputTargetRuntime> runtimes,
                                CanonicalStartList startList, String competitionTimeZone,
                                CompetitionTimeZoneSource competitionTimeZoneSource,
                                List<String> notices) {
        return status(snapshot, runtimes, startList, competitionTimeZone,
                competitionTimeZoneSource, notices, ProtocolVariant.UNKNOWN);
    }

    public static String status(CanonicalSnapshot snapshot, List<OutputTargetRuntime> runtimes,
                                CanonicalStartList startList, String competitionTimeZone,
                                CompetitionTimeZoneSource competitionTimeZoneSource,
                                List<String> notices, ProtocolVariant protocolVariant) {
        return status(snapshot, runtimes, startList, competitionTimeZone, competitionTimeZoneSource, notices,
                protocolVariant, SourceDiagnostics.none());
    }

    public static String status(CanonicalSnapshot snapshot, List<OutputTargetRuntime> runtimes,
                                CanonicalStartList startList, String competitionTimeZone,
                                CompetitionTimeZoneSource competitionTimeZoneSource,
                                List<String> notices, ProtocolVariant protocolVariant,
                                SourceDiagnostics diagnostics) {
        return status(snapshot, runtimes, startList, competitionTimeZone, competitionTimeZoneSource, notices,
                protocolVariant, diagnostics, ResultAddresses.View.NONE, null);
    }

    /** @param resultAddresses the addresses to pass on to speakers and spectators (#126) */
    public static String status(CanonicalSnapshot snapshot, List<OutputTargetRuntime> runtimes,
                                CanonicalStartList startList, String competitionTimeZone,
                                CompetitionTimeZoneSource competitionTimeZoneSource,
                                List<String> notices, ProtocolVariant protocolVariant,
                                SourceDiagnostics diagnostics, ResultAddresses.View resultAddresses,
                                UpdateCheck.View update) {
        return status(snapshot, runtimes, startList, competitionTimeZone, competitionTimeZoneSource, notices,
                protocolVariant, diagnostics, resultAddresses, update, null);
    }

    /** @param config the stored configuration, whose section fingerprints the status carries (#229) */
    public static String status(CanonicalSnapshot snapshot, List<OutputTargetRuntime> runtimes,
                                CanonicalStartList startList, String competitionTimeZone,
                                CompetitionTimeZoneSource competitionTimeZoneSource,
                                List<String> notices, ProtocolVariant protocolVariant,
                                SourceDiagnostics diagnostics, ResultAddresses.View resultAddresses,
                                UpdateCheck.View update, BridgeConfig config) {
        List<OutputView> outputs = runtimes.stream()
                .map(runtime -> new OutputView(runtime.targetId(), runtime.state().name(),
                        runtime.lastAckedSourceRevision(), runtime.retryAttempt(), runtime.lastError(),
                        runtime.lastAckAt() == null ? null : runtime.lastAckAt().toString()))
                .toList();
        SourceDiagnosticsView source = new SourceDiagnosticsView(diagnostics.reason(),
                diagnostics.lastDataAt() == null ? null : diagnostics.lastDataAt().toString(),
                diagnostics.reconnects(), diagnostics.rejectedLastMinute(), diagnostics.recording(),
                diagnostics.recordingProblem(), diagnostics.recordingDirectory());
        return ContractJson.write(new StatusView(snapshot.sourceRevision(),
                snapshot.state().sourceHealth().name(), snapshot.state().clock(), outputs,
                startList(startList),
                new TimeZoneView(competitionTimeZone, competitionTimeZoneSource.name()),
                List.copyOf(notices), protocolVariant, protocolVariant == ProtocolVariant.LEGACY
                        ? "Legacy-Protokoll erkannt – Update auf WinLaufen 18+ empfohlen." : null, source,
                HostPlatform.current(), resultAddresses, update, config == null ? null : revisions(config)));
    }

    /** The result of one accepted import, shown to the operator right after the upload. */
    /** The import result: the adopted stock plus how the file was read (#38). */
    public record StartListImportView(long generation, String source, String sourceLabel,
                                      int entryCount, int classCount, String encoding,
                                      List<String> notes, int changeCount,
                                      int emptiedStartTimes) { }

    public static String startListResult(CanonicalStartList startList, String encoding) {
        return startListResult(startList, encoding, List.of());
    }

    /** {@code notes}: remarks of the import, for example participants not taken over (#158). */
    public static String startListResult(CanonicalStartList startList, String encoding,
                                         List<String> notes) {
        StartListView view = startList(startList);
        return ContractJson.write(new StartListImportView(view.generation(), view.source(),
                view.sourceLabel(), view.entryCount(), view.classCount(), encoding,
                List.copyOf(notes), view.changeCount(), view.emptiedStartTimes()));
    }

    public static StartListView startList(CanonicalStartList startList) {
        StartListOrigin origin = startList.competitionInfoOrigin();
        StartListChanges.Result changes = startList.changes();
        return new StartListView(startList.generation(), startList.source().name(),
                startList.sourceLabel(), startList.entries().size(), classCount(startList),
                startList.importedAt() == null ? null : startList.importedAt().toString(),
                origin == null ? null
                        : new CompetitionInfoView(origin.sourceLabel(), origin.importedAt().toString(),
                                PublicEvent.fromFile(startList.competitionInfo())),
                changes.count(), changes.emptiedStartTimes(),
                changes.changes().subList(0, Math.min(changes.changes().size(), MAX_CHANGES_SHOWN)),
                startList.heatCount(),
                startList.heatCount() == 0 ? null : new HeatReleaseView(
                        sorted(startList.release().manual()), sorted(startList.release().results()),
                        sorted(startList.release().recorded())));
    }

    private static List<Integer> sorted(java.util.Set<Integer> heats) {
        return heats.stream().sorted().toList();
    }

    private static int classCount(CanonicalStartList startList) {
        return (int) startList.entries().stream()
                .map(StartListEntry::className)
                .distinct()
                .count();
    }

    /** #98: whose password changed, and the hints to show (short password, unusable limits). */
    public record PasswordChangedView(String user, List<String> notes) { }

    public static String passwordChanged(String user, List<String> notes) {
        return ContractJson.write(new PasswordChangedView(user, List.copyOf(notes)));
    }

    /** #13: the answer to an update request, the same object as {@code update} in the status. */
    public static String update(UpdateCheck.View update) {
        return ContractJson.write(update);
    }

    public static String error(String message) {
        return ContractJson.write(new ErrorView(message == null ? "Unbekannter Fehler" : message));
    }

    private static TargetView view(OutputTargetConfig target) {
        return new TargetView(target.id(), target.type().name(), target.enabled(),
                target.endpoint().toString(), target.channelId(), true,
                EndpointPolicy.transportWarning(target.type(), target.endpoint()),
                BridgeKey.id(target.secret()));
    }
}
