package de.winlaufen.web.bridge;

import de.winlaufen.web.bridge.config.BridgeConfig;
import de.winlaufen.web.bridge.config.BridgeConfigStore;
import de.winlaufen.web.bridge.control.BridgeControlAccounts;
import de.winlaufen.web.bridge.control.BridgeControlServer;
import de.winlaufen.web.bridge.control.ResultAddresses;
import de.winlaufen.web.bridge.control.UpdateCheck;
import de.winlaufen.web.bridge.output.OutputTargetManager;
import de.winlaufen.web.bridge.source.winlaufen.StreamRecorder;
import de.winlaufen.web.bridge.source.winlaufen.WinLaufenClient;
import de.winlaufen.web.bridge.startlist.CanonicalStartList;
import de.winlaufen.web.bridge.startlist.HeatResults;
import de.winlaufen.web.bridge.startlist.StartListImport;
import de.winlaufen.web.bridge.startlist.StartListSource;
import de.winlaufen.web.bridge.startlist.PublicEvent;
import de.winlaufen.web.bridge.startlist.StartListStore;
import de.winlaufen.web.bridge.state.CanonicalStateStore;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Bridge runtime. Owns the WinLaufen source, the canonical state, the organiser configuration and
 * the output fan-out. It starts without a live server and never serves the web viewer.
 */
public final class BridgeMain {

    private BridgeMain() { }

    public static void main(String[] args) {
        if (args.length == 1 && "--check".equals(args[0])) {
            System.exit(ConfigCheck.run(BridgeConfigStore.fromSystemProperties().path(), System.out));
        }
        if (args.length > 0) {
            System.exit(AccountCommand.run(args, BridgeConfigStore.fromSystemProperties().path(),
                    System.console(), System.out, System.err));
        }
        try {
            run();
        } catch (Exception ex) {
            System.err.println("WinLaufen Web Bridge konnte nicht gestartet werden: " + ex.getMessage());
            System.exit(1);
        }
    }

    private static void run() throws Exception {
        BridgeConfigStore configStore = BridgeConfigStore.fromSystemProperties();
        BridgeConfigStore.LoadResult loaded = configStore.loadWithNotices();
        loaded.notices().forEach(notice -> System.out.println("Hinweis: " + notice));
        if (loaded.keysCreated()) {
            // The new key must survive a restart, or the approval would be lost with it.
            configStore.save(loaded.config());
        }

        AtomicReference<BridgeConfig> config = new AtomicReference<>(loaded.config());
        AtomicReference<List<String>> notices = new AtomicReference<>(loaded.notices());
        StartListStore startLists = openStartLists(configStore.path());
        CanonicalStateStore state = new CanonicalStateStore(
                PublicEvent.published(config.get().presentation(), startLists.current().competitionInfo()),
                config.get().competitionTimeZone());
        Consumer<CanonicalStartList> publishEvent = eventFollowsStartList(configStore, config, state);
        startLists.addListener(publishEvent);
        // #199: results of a heat release it in the start list, on a thread of its own.
        releaseHeatsOnResults(state, startLists, heatReleaseThread());
        // #26: recording follows the switch in Bridge Control; nothing is written while it is off.
        StreamRecorder recorder = new StreamRecorder(StreamRecorder.directoryFor(configStore.path()));
        recorder.enabled(config.get().sourceRecording());
        WinLaufenClient source = new WinLaufenClient(config.get().sourceHost(), state, recorder);
        String streamId = UUID.randomUUID().toString();
        OutputTargetManager outputs = new OutputTargetManager(config.get().targets(), streamId,
                state, startLists);

        BridgeControlAccounts accounts = new BridgeControlAccounts(
                BridgeControlAccounts.nextTo(configStore.path()));
        if (accounts.locked()) {
            System.out.println("WARNUNG: Bridge Control ist gesperrt, keine gültige Kontendatei ("
                    + accounts.file() + "). " + BridgeControlAccounts.remedy());
        }
        BridgeControlServer[] control = new BridgeControlServer[1];
        AtomicBoolean stopped = new AtomicBoolean();
        Runnable shutdown = () -> {
            if (!stopped.compareAndSet(false, true)) {
                return;
            }
            if (control[0] != null) {
                control[0].close();
            }
            source.close();
            outputs.close();
        };

        try {
            control[0] = new BridgeControlServer(config.get().controlBindAddress(),
                    config.get().controlPort(), state, configStore, startLists, config::get,
                    outputs::runtimes, next -> {
                        apply(config, next, source, recorder, state, outputs, startLists);
                        notices.set(noticesAfterSave(configStore, notices.get()));
                    },
                    notices::get, source::protocolVariant, accounts, source::diagnostics,
                    new ResultAddresses(), new UpdateCheck(),
                    parsed -> newCompetition(outputs, startLists, state, parsed, () -> {
                        dropOperatorEvent(configStore, config);
                        publishEvent.accept(startLists.current());
                    }));
            control[0].start();
            outputs.start();
            source.start();
            Runtime.getRuntime().addShutdownHook(
                    Thread.ofPlatform().name("bridge-shutdown").unstarted(shutdown));
            System.out.printf("Bridge Control läuft auf %s:%d (Stream %s)%n",
                    config.get().controlBindAddress(), config.get().controlPort(), streamId);
            System.out.println("Konfiguration: " + configStore.path());
            System.out.println("Startliste: " + startListSummary(startLists));
            System.out.println("Aufzeichnung der WinLaufen-Daten: "
                    + (recorder.enabled() ? "an, " : "aus; Ablage bei Bedarf ") + recorder.directory());
            new CountDownLatch(1).await();
        } catch (Exception ex) {
            shutdown.run();
            throw ex;
        }
    }

    /**
     * #166: the operator's new competition. The start list is persisted first; if that fails,
     * nothing else changes. Then the competition is cleared, and every target continues in a new
     * stream, so no receiver mistakes the new competition for a continuation of the previous one.
     */
    static CanonicalStartList newCompetition(OutputTargetManager outputs, StartListStore startLists,
                                             CanonicalStateStore state, StartListImport parsed)
            throws IOException {
        return newCompetition(outputs, startLists, state, parsed, () -> { });
    }

    /**
     * {@code afterRestart} (#193) removes the operator's event entries and publishes the
     * presentation without them. It runs only after the start list was persisted: if that fails,
     * nothing else changes, the entries included (#166).
     */
    static CanonicalStartList newCompetition(OutputTargetManager outputs, StartListStore startLists,
                                             CanonicalStateStore state, StartListImport parsed,
                                             Runnable afterRestart) throws IOException {
        CanonicalStartList[] adopted = new CanonicalStartList[1];
        String streamId = UUID.randomUUID().toString();
        outputs.newStream(streamId, () -> {
            // #199: the state is cleared once the start list is persisted and before its listeners
            // run, so the results of the previous competition release no heat of the new one.
            adopted[0] = startLists.restart(parsed, state::newCompetition);
            afterRestart.run();
        });
        System.out.printf("Neuer Wettkampf: Stream %s%n", streamId);
        return adopted[0];
    }

    /**
     * #193: "Neuer Wettkampf" and a new competition file discard what the operator entered for the
     * previous event, so a title typed for one competition never stands above the next one.
     */
    static void forgetOperatorEvent(BridgeConfigStore configStore, AtomicReference<BridgeConfig> config)
            throws IOException {
        BridgeConfig old = config.get();
        if (old.presentation().event() == null) {
            return;
        }
        BridgeConfig next = withoutEvent(old);
        configStore.save(next);
        config.set(next);
    }

    private static BridgeConfig withoutEvent(BridgeConfig old) {
        return new BridgeConfig(old.sourceType(), old.sourceHost(), old.controlBindAddress(),
                old.controlPort(), old.targets(), old.presentation().withEvent(null),
                old.competitionTimeZone());
    }

    /**
     * #193: discards the operator's event entries once the new start list is in force. Should the
     * configuration not be writable, they are still dropped for this run, so the file's values are
     * shown, and the failure is reported; the start list is not taken back for it.
     */
    static void dropOperatorEvent(BridgeConfigStore configStore, AtomicReference<BridgeConfig> config) {
        try {
            forgetOperatorEvent(configStore, config);
        } catch (IOException ex) {
            config.set(withoutEvent(config.get()));
            System.out.println("WARNUNG: Einträge zur Veranstaltung nicht gelöscht ("
                    + configStore.path() + "): " + ex.getMessage());
        }
    }

    /**
     * #193: the presentation after a start list was adopted. A competition file brings the event's
     * values from the file and replaces the operator's entries; an export carries no event and
     * leaves them alone.
     */
    static Consumer<CanonicalStartList> eventFollowsStartList(BridgeConfigStore configStore,
                                                              AtomicReference<BridgeConfig> config,
                                                              CanonicalStateStore state) {
        return list -> {
            if (list.source() == StartListSource.IMPORT_WTK) {
                dropOperatorEvent(configStore, config);
            }
            state.presentation(PublicEvent.published(config.get().presentation(), list.competitionInfo()));
        };
    }

    /**
     * #199: releases the heats WinLaufen delivers results for. The competition state calls its
     * listeners under its own lock, and import, release and "Neuer Wettkampf" take the start list's
     * lock before the state's. The release therefore never runs in the listener: it is handed to
     * {@code executor}, a thread of its own in the bridge, and determines the heats under the start
     * list's lock from the state current then. Only a snapshot with a heat to add is handed on.
     *
     * @return a handle that removes the listener again
     */
    static AutoCloseable releaseHeatsOnResults(CanonicalStateStore state, StartListStore startLists,
                                               Executor executor) {
        return state.addListener(snapshot -> {
            Set<Integer> heats = HeatResults.heats(snapshot.state().competition(), startLists.current());
            if (!heats.isEmpty() && !startLists.current().release().results().containsAll(heats)) {
                executor.execute(() -> releaseHeatsByResults(state, startLists));
            }
        });
    }

    /** #199: the release itself, on the release thread; a failure is logged only. */
    static void releaseHeatsByResults(CanonicalStateStore state, StartListStore startLists) {
        try {
            startLists.releaseByResults(list -> HeatResults.heats(state.get().state().competition(), list));
        } catch (IOException ex) {
            System.out.println("WARNUNG: Freigabe der Heats mit Ergebnissen nicht gespeichert: "
                    + ex.getMessage());
        }
    }

    /** The one daemon thread that releases heats by results, in order. */
    static Executor heatReleaseThread() {
        return Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "heat-release");
            thread.setDaemon(true);
            return thread;
        });
    }

    /**
     * Opens the start-list store next to the organiser configuration and adopts a previously
     * imported start list.
     *
     * <p>A start list the operator imported is organiser data, not WinLaufen source state, so it
     * is the one thing the bridge keeps on disk across restarts. The canonical competition state
     * stays memory-only: it would otherwise pretend to be live data after a restart.
     *
     * <p>An unreadable file does not stop the bridge. Live results must not depend on a start
     * list, so the bridge reports the problem and starts without one instead of refusing to run.
     * The broken file is left untouched; the next successful import replaces it.
     */
    static StartListStore openStartLists(Path configPath) {
        Path path = StartListStore.pathBesideConfig(configPath);
        try {
            return StartListStore.open(path);
        } catch (IOException ex) {
            System.out.println("WARNUNG: " + ex.getMessage());
            System.out.println("WARNUNG: Bridge startet ohne Startliste. Bitte die Startliste in "
                    + "Bridge Control erneut importieren.");
            return StartListStore.emptyAt(path);
        }
    }

    private static String startListSummary(StartListStore startLists) {
        CanonicalStartList current = startLists.current();
        if (!current.isPresent()) {
            return "keine importiert (" + startLists.path() + ")";
        }
        return current.sourceLabel() + ", " + current.entries().size()
                + " Teilnehmer, Generation " + current.generation()
                + " (" + startLists.path() + ")";
    }

    /**
     * Applies a configuration change to exactly the components it affects. Targets are reconciled
     * incrementally, so an unrelated target keeps its connection, ACK state and retry counter.
     */
    static void apply(AtomicReference<BridgeConfig> config, BridgeConfig next,
                      WinLaufenClient source, StreamRecorder recorder, CanonicalStateStore state,
                      OutputTargetManager outputs, StartListStore startLists) {
        BridgeConfig old = config.getAndSet(next);
        if (old.sourceRecording() != next.sourceRecording()) {
            recorder.enabled(next.sourceRecording());
        }
        // #26: a recording starts with its connection, so switching it on connects anew.
        if (!old.sourceHost().equals(next.sourceHost())
                || next.sourceRecording() && !old.sourceRecording()) {
            source.reconnectTo(next.sourceHost());
        }
        if (!old.presentation().equals(next.presentation())) {
            state.presentation(PublicEvent.published(next.presentation(),
                    startLists.current().competitionInfo()));
        }
        if (!old.targets().equals(next.targets())) {
            outputs.reconfigure(next.targets());
        }
        if (!java.util.Objects.equals(old.competitionTimeZone(), next.competitionTimeZone())) {
            state.competitionTimeZone(next.competitionTimeZone());
        }
    }

    /**
     * A save rewrites the whole file, so what the start reported about it (an unusable zone, a
     * migrated value) may no longer be true. The file as it now stands decides.
     */
    static List<String> noticesAfterSave(BridgeConfigStore store, List<String> previous) {
        try {
            return store.loadWithNotices().notices();
        } catch (IOException | RuntimeException unreadable) {
            return previous;
        }
    }
}
