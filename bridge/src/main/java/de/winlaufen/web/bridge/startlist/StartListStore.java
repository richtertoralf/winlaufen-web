package de.winlaufen.web.bridge.startlist;

import de.winlaufen.web.bridge.config.BridgeConfigStore;
import de.winlaufen.web.contract.CompetitionInfo;
import de.winlaufen.web.contract.ContractJson;
import de.winlaufen.web.contract.ContractLimits;
import de.winlaufen.web.contract.StartListMember;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Holds the one start list the bridge currently works with and keeps it across restarts.
 *
 * <p>The store offers {@link #current()} and {@link #replace(StartListImport)}, and for the
 * operator's new competition {@link #restart(StartListImport)}. There is deliberately no merge and
 * no patch: a start list is a whole stock, and a new import replaces it completely, whether it is
 * an export or the competition file (#158). Otherwise a bib that belonged to one participant in an
 * earlier list could survive into a later one and silently resolve to the wrong person, and a
 * participant removed in WinLaufen could come back from an older file. Only the tender data of
 * the last competition file survive the import of an export.
 *
 * <p>{@code replace} is all-or-nothing. The new list is built and validated first, then persisted,
 * and only a successful persist makes it current. Every failure — an invalid list, a full disk, a
 * crash mid-write — leaves both the in-memory and the persisted start list exactly as they were,
 * and leaves the generation untouched.
 *
 * <p>This is organiser-supplied data, not WinLaufen source state. It is therefore persisted, while
 * the canonical competition state from TCP 4444 stays memory-only by design: a stored start list is
 * exactly as current as the operator's last import, whereas a stored competition state would
 * pretend to be live data it is not.
 *
 * <p>Adopting a start list says nothing about the competition. It is not a statement that a new
 * competition started, and this class never derives one; only {@link #restart} follows such a
 * statement, made by the operator.
 */
public final class StartListStore {

    /** Format marker of the persisted file, so a future change can be recognised. */
    static final String FILE_VERSION = "1";

    private static final String FILE_NAME = "startlist.properties";

    private final Path path;
    private final AtomicReference<CanonicalStartList> current;
    private final List<Consumer<CanonicalStartList>> listeners = new CopyOnWriteArrayList<>();
    private final Clock clock;

    private StartListStore(Path path, CanonicalStartList initial, Clock clock) {
        this.path = path;
        this.current = new AtomicReference<>(initial);
        this.clock = clock;
    }

    /**
     * Opens the store at {@code path} and adopts a previously persisted start list.
     *
     * @throws IOException if the file exists but cannot be read as a complete start list; a
     *                     half-written file is never silently accepted as the current stock
     */
    public static StartListStore open(Path path) throws IOException {
        return open(path, Clock.systemUTC());
    }

    /** {@link #open(Path)} with the clock that stamps each import; for tests. */
    static StartListStore open(Path path, Clock clock) throws IOException {
        return new StartListStore(path, load(path), clock);
    }

    /**
     * A store at {@code path} that starts without a start list, whatever the file there contains.
     *
     * <p>Only for a caller that has already reported an unreadable file. The bridge uses it so
     * that a broken start list cannot stop live results, which do not depend on one. The file is
     * left as it is until the next successful {@link #replace} overwrites it; the generations it
     * contained are lost with it, and counting restarts at one.
     */
    public static StartListStore emptyAt(Path path) {
        return new StartListStore(path, CanonicalStartList.empty(), Clock.systemUTC());
    }

    /**
     * Opens the store next to the organiser configuration, so both live in the same directory a
     * deployment already provides — {@code /etc/winlaufen-web}, {@code C:\ProgramData\WinLaufen
     * Web} or {@code ${user.home}/.winlaufen-web}.
     */
    public static StartListStore besideConfig(Path configPath) throws IOException {
        return open(pathBesideConfig(configPath));
    }

    /** Where {@link #besideConfig} would put the file, without opening it. */
    public static Path pathBesideConfig(Path configPath) {
        return configPath.resolveSibling(FILE_NAME);
    }

    /** The location that {@link BridgeConfigStore#fromSystemProperties()} resolves to. */
    public static StartListStore fromSystemProperties() throws IOException {
        return besideConfig(BridgeConfigStore.fromSystemProperties().path());
    }

    public Path path() {
        return path;
    }

    /** The start list in force right now; {@link CanonicalStartList#empty()} before any import. */
    public CanonicalStartList current() {
        return current.get();
    }

    /**
     * Notified after a new start list has become current, so the output fan-out can publish it.
     *
     * <p>Deliberately not called for a rejected import: a listener only ever sees a start list
     * that was validated and persisted. The same shape as
     * {@code CanonicalStateStore.addListener}.
     *
     * @return a handle that removes the listener again
     */
    public AutoCloseable addListener(Consumer<CanonicalStartList> listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    /**
     * Replaces the whole start list with {@code parsed} and gives it the next generation.
     *
     * <p>An export or a competition file alike replaces every entry. The tender data come with a
     * competition file; after an export the previous ones stay. {@link CanonicalStartList#changes()}
     * tells the operator what this import changed against the previous start list.
     *
     * <p>Synchronised so that two concurrent imports cannot receive the same generation or
     * interleave their writes.
     *
     * @return the adopted start list
     * @throws StartListFormatException if the import violates a canonical rule, for example a bib
     *                                  appearing twice in the same class
     * @throws IOException              if it could not be persisted; the previous start list stays
     *                                  in force
     */
    public synchronized CanonicalStartList replace(StartListImport parsed) throws IOException {
        CanonicalStartList previous = current.get();
        Instant now = clock.instant();
        CompetitionInfo info = previous.competitionInfo();
        StartListOrigin infoOrigin = previous.competitionInfoOrigin();
        if (parsed.source() == StartListSource.IMPORT_WTK) {
            info = parsed.competitionInfo();
            infoOrigin = info == null ? null
                    : new StartListOrigin(parsed.source(), parsed.sourceLabel(), now);
        }
        CanonicalStartList next = new CanonicalStartList(previous.generation() + 1,
                parsed.source(), parsed.sourceLabel(), parsed.entries(), now, info, infoOrigin,
                previous.isPresent()
                        ? StartListChanges.between(previous.entries(), parsed.entries())
                        : StartListChanges.Result.NONE,
                // #199: an export keeps the operator's release and the one by results; a
                // competition file, imported only for a good reason, starts without them.
                // Recorded heats always come with the file.
                parsed.source() == StartListSource.IMPORT_WTK
                        ? HeatRelease.NONE.withRecorded(parsed.recordedHeats())
                        : previous.release().withRecorded(parsed.recordedHeats()));
        write(next);
        current.set(next);
        listeners.forEach(listener -> listener.accept(next));
        return next;
    }

    /**
     * #199: the heats the operator releases in Bridge Control, from 0; replaces the previous choice.
     * A changed release changes what is published and is therefore a new generation.
     *
     * @throws IOException if it could not be persisted; the previous release stays in force
     */
    public synchronized CanonicalStartList releaseHeats(Set<Integer> heats) throws IOException {
        CanonicalStartList previous = current.get();
        if (!previous.isPresent()) {
            throw new IllegalArgumentException("Keine Startliste importiert");
        }
        return adopt(previous, previous.release().withManual(heats));
    }

    /**
     * #229: as {@link #releaseHeats(Set)}, but only if the start list is still the import of
     * {@code importedAt} and the operator's release still {@code manual}, as the page showed them.
     * Not the generation: every release, also one by results, gives a new one.
     *
     * @return the start list now in force, or {@code null} if it or the release changed in the
     *         meantime; nothing is written then
     */
    public synchronized CanonicalStartList releaseHeats(Set<Integer> heats, String importedAt, Set<Integer> manual)
            throws IOException {
        CanonicalStartList previous = current.get();
        if (previous.isPresent() && (!imported(previous).equals(importedAt) || !previous.release().manual().equals(manual))) {
            return null;
        }
        return releaseHeats(heats);
    }

    /** The import a start list comes from, as the status shows it; {@code ""} when unknown. */
    public static String imported(CanonicalStartList list) {
        return list.importedAt() == null ? "" : list.importedAt().toString();
    }

    /**
     * #199: WinLaufen delivered results for these heats, from 0, so they have taken place and are
     * released. Nothing happens, and nothing is written, if they add no heat.
     */
    public synchronized CanonicalStartList releaseByResults(Set<Integer> heats) throws IOException {
        return releaseByResults(list -> heats);
    }

    /**
     * As above, with the heats determined under this store's lock from the start list then in
     * force. The bridge passes the heats with results in the current competition state, read
     * without a lock: so a release never combines the results of a previous competition with the
     * start list of the next one, and this store's lock is never taken while the competition
     * state's lock is held (#199).
     */
    public synchronized CanonicalStartList releaseByResults(
            java.util.function.Function<CanonicalStartList, Set<Integer>> heatsWithResults)
            throws IOException {
        CanonicalStartList previous = current.get();
        HeatRelease release = previous.release().withResults(heatsWithResults.apply(previous));
        if (!previous.isPresent() || release == previous.release()) {
            return previous;
        }
        return adopt(previous, release);
    }

    private CanonicalStartList adopt(CanonicalStartList previous, HeatRelease release)
            throws IOException {
        if (release.equals(previous.release())) {
            return previous;
        }
        CanonicalStartList next = new CanonicalStartList(previous.generation() + 1,
                previous.source(), previous.sourceLabel(), previous.entries(),
                previous.importedAt(), previous.competitionInfo(), previous.competitionInfoOrigin(),
                previous.changes(), release);
        write(next);
        current.set(next);
        listeners.forEach(listener -> listener.accept(next));
        return next;
    }

    /**
     * #166: the start list of a new competition, the one time the store is emptied on purpose.
     *
     * <p>The operator's statement "a new competition starts" discards the previous start list with
     * the previous results, tender data included. Without a new file the store is empty again
     * (generation 0) and the persisted file is removed; with one, the list becomes generation 1.
     * The bridge begins a new stream with this step, and generations are only comparable within
     * one stream.
     *
     * <p>All-or-nothing like {@link #replace}: persisted first, current only after that.
     *
     * @param parsed the start list of the new competition, or {@code null} for none
     * @return the start list now in force
     * @throws IOException if it could not be persisted; the previous start list stays in force
     */
    public synchronized CanonicalStartList restart(StartListImport parsed) throws IOException {
        return restart(parsed, () -> { });
    }

    /**
     * As above; {@code beforePublish} runs after the start list was persisted and before any
     * listener sees it. "Neuer Wettkampf" clears the competition state there, so that no listener
     * combines the new start list with the results of the previous competition (#199).
     */
    public synchronized CanonicalStartList restart(StartListImport parsed, Runnable beforePublish)
            throws IOException {
        CanonicalStartList next;
        if (parsed == null) {
            next = CanonicalStartList.empty();
            Files.deleteIfExists(path);
        } else {
            Instant now = clock.instant();
            CompetitionInfo info = parsed.source() == StartListSource.IMPORT_WTK
                    ? parsed.competitionInfo() : null;
            next = new CanonicalStartList(1, parsed.source(), parsed.sourceLabel(),
                    parsed.entries(), now, info,
                    info == null ? null : new StartListOrigin(parsed.source(), parsed.sourceLabel(), now),
                    StartListChanges.Result.NONE,
                    // #199: a new competition begins without any release.
                    HeatRelease.NONE.withRecorded(parsed.recordedHeats()));
            write(next);
        }
        current.set(next);
        beforePublish.run();
        listeners.forEach(listener -> listener.accept(next));
        return next;
    }

    // --- Persistence ---------------------------------------------------------------------------

    /**
     * The file is an internal detail of this store, not a published contract. It uses
     * {@code java.util.Properties} because that is the format the bridge already stores its
     * organiser configuration in, so no new state technology enters the project.
     */
    private void write(CanonicalStartList list) throws IOException {
        Properties values = new Properties();
        values.setProperty("startlist.version", FILE_VERSION);
        values.setProperty("startlist.generation", Long.toString(list.generation()));
        values.setProperty("startlist.source", list.source().name());
        values.setProperty("startlist.sourceLabel", list.sourceLabel());
        if (list.importedAt() != null) {
            values.setProperty("startlist.importedAt", list.importedAt().toString());
        }
        if (list.competitionInfo() != null) {
            // #158: the tender data with their own origin; they survive the import of an export.
            StartListOrigin origin = list.competitionInfoOrigin();
            values.setProperty("competitionInfo.json", ContractJson.write(list.competitionInfo()));
            values.setProperty("competitionInfo.source", origin.source().name());
            values.setProperty("competitionInfo.sourceLabel", origin.sourceLabel());
            values.setProperty("competitionInfo.importedAt", origin.importedAt().toString());
        }
        // #199: the release of heats, from 0, one key per reason.
        put(values, "release.manual", heats(list.release().manual()));
        put(values, "release.results", heats(list.release().results()));
        put(values, "release.recorded", heats(list.release().recorded()));
        writeEntries(values, list.entries());
        writeAtomically(values);
    }

    private static void writeEntries(Properties values, List<StartListEntry> entries) {
        values.setProperty("entries.count", Integer.toString(entries.size()));
        for (int index = 0; index < entries.size(); index++) {
            StartListEntry entry = entries.get(index);
            String prefix = "entries." + index + ".";
            values.setProperty(prefix + "bib", entry.bib());
            values.setProperty(prefix + "class", entry.className());
            put(values, prefix + "startTime", entry.startTime());
            put(values, prefix + "lastName", entry.lastName());
            put(values, prefix + "firstName", entry.firstName());
            put(values, prefix + "club", entry.club());
            put(values, prefix + "association", entry.association());
            put(values, prefix + "course", entry.course());
            put(values, prefix + "birthYear", entry.birthYear());
            put(values, prefix + "gender", entry.gender());
            put(values, prefix + "nation", entry.nation());
            put(values, prefix + "teamName", entry.teamName());
            put(values, prefix + "computed", String.join(",", entry.computed()));
            // #189: one key per heat, so an empty value keeps its place.
            if (!entry.heatStartTimes().isEmpty()) {
                values.setProperty(prefix + "heatStartTimes.count",
                        Integer.toString(entry.heatStartTimes().size()));
            }
            for (int heat = 0; heat < entry.heatStartTimes().size(); heat++) {
                put(values, prefix + "heatStartTimes." + heat, entry.heatStartTimes().get(heat));
            }
            if (!entry.members().isEmpty()) {
                values.setProperty(prefix + "members.count",
                        Integer.toString(entry.members().size()));
            }
            for (int member = 0; member < entry.members().size(); member++) {
                StartListMember value = entry.members().get(member);
                String memberPrefix = prefix + "members." + member + ".";
                values.setProperty(memberPrefix + "position", Integer.toString(value.position()));
                put(values, memberPrefix + "firstName", value.firstName());
                put(values, memberPrefix + "lastName", value.lastName());
                put(values, memberPrefix + "club", value.club());
            }
        }
    }

    /** Absent and empty mean the same thing, so empty values are not written out. */
    private static void put(Properties values, String key, String value) {
        if (!value.isEmpty()) {
            values.setProperty(key, value);
        }
    }

    /**
     * Writes a complete temporary file first and then replaces the current one in a single move.
     * A reader therefore sees either the old start list or the new one, never a partial write, and
     * a crash before the move leaves the previous file untouched. Identical to the way the
     * organiser configuration is written.
     */
    private void writeAtomically(Properties values) throws IOException {
        Files.createDirectories(path.getParent());
        Path temporary = Files.createTempFile(path.getParent(), "startlist", ".tmp");
        try {
            try (OutputStream output = Files.newOutputStream(temporary)) {
                values.store(output, "WinLaufen Web Bridge Startliste");
            }
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /**
     * Reads a persisted start list. Anything that does not read back as the complete stock it
     * claims to be — a missing count, a missing entry, an unknown format version — is an error
     * rather than a silently shortened start list.
     */
    private static CanonicalStartList load(Path path) throws IOException {
        if (!Files.exists(path)) {
            return CanonicalStartList.empty();
        }
        Properties values = new Properties();
        try (InputStream input = Files.newInputStream(path)) {
            values.load(input);
        }
        try {
            String version = required(values, "startlist.version");
            long generation = Long.parseLong(required(values, "startlist.generation"));
            StartListSource source = StartListSource.valueOf(required(values, "startlist.source"));
            String sourceLabel = values.getProperty("startlist.sourceLabel", "");
            if (!FILE_VERSION.equals(version)) {
                throw new IllegalArgumentException("Unbekannte Dateiversion: " + version);
            }
            String importedAt = values.getProperty("startlist.importedAt");
            String json = values.getProperty("competitionInfo.json");
            CompetitionInfo info = null;
            StartListOrigin origin = null;
            if (json != null) {
                info = ContractJson.readCompetitionInfo(json);
                origin = new StartListOrigin(
                        StartListSource.valueOf(required(values, "competitionInfo.source")),
                        values.getProperty("competitionInfo.sourceLabel", ""),
                        Instant.parse(required(values, "competitionInfo.importedAt")));
            }
            // A file written before #199 has no release, which is what it was.
            HeatRelease release = new HeatRelease(heats(values.getProperty("release.manual", "")),
                    heats(values.getProperty("release.results", "")),
                    heats(values.getProperty("release.recorded", "")));
            return new CanonicalStartList(generation, source, sourceLabel,
                    readEntries(values), importedAt == null ? null : Instant.parse(importedAt),
                    info, origin, StartListChanges.Result.NONE, release);
        } catch (IllegalArgumentException | DateTimeParseException
                 | com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IOException("Gespeicherte Startliste in " + path + " ist unbrauchbar: "
                    + ex.getMessage(), ex);
        }
    }

    private static String heats(Set<Integer> heats) {
        return String.join(",", heats.stream().sorted().map(String::valueOf).toList());
    }

    private static Set<Integer> heats(String text) {
        Set<Integer> heats = new java.util.TreeSet<>();
        for (String part : text.split(",")) {
            if (!part.isBlank()) {
                heats.add(Integer.parseInt(part.strip()));
            }
        }
        return heats;
    }

    private static List<StartListEntry> readEntries(Properties values) {
        int count = Integer.parseInt(required(values, "entries.count"));
        if (count < 0 || count > CanonicalStartList.MAX_ENTRIES) {
            throw new IllegalArgumentException("Ungültige Teilnehmerzahl: " + count);
        }
        List<StartListEntry> entries = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            String prefix = "entries." + index + ".";
            String computed = values.getProperty(prefix + "computed", "");
            entries.add(new StartListEntry(
                    required(values, prefix + "bib"),
                    required(values, prefix + "class"),
                    values.getProperty(prefix + "startTime", ""),
                    values.getProperty(prefix + "lastName", ""),
                    values.getProperty(prefix + "firstName", ""),
                    values.getProperty(prefix + "club", ""),
                    values.getProperty(prefix + "association", ""),
                    values.getProperty(prefix + "course", ""),
                    values.getProperty(prefix + "birthYear", ""),
                    values.getProperty(prefix + "gender", ""),
                    values.getProperty(prefix + "nation", ""),
                    values.getProperty(prefix + "teamName", ""),
                    members(values, prefix),
                    computed.isEmpty() ? List.of() : List.of(computed.split(",")),
                    heatStartTimes(values, prefix)));
        }
        return entries;
    }

    /** #189: the heat start times of one entry; a file written before has none. */
    private static List<String> heatStartTimes(Properties values, String prefix) {
        int count = Integer.parseInt(values.getProperty(prefix + "heatStartTimes.count", "0"));
        if (count < 0 || count > ContractLimits.MAX_HEATS) {
            throw new IllegalArgumentException("Ungültige Zahl der Heat-Startzeiten: " + count);
        }
        List<String> times = new ArrayList<>(count);
        for (int heat = 0; heat < count; heat++) {
            times.add(values.getProperty(prefix + "heatStartTimes." + heat, ""));
        }
        return times;
    }

    /**
     * The members of one entry. A file written before #74 has no member keys and reads as an
     * entry without members, which is what it was.
     */
    private static List<StartListMember> members(Properties values, String prefix) {
        int count = Integer.parseInt(values.getProperty(prefix + "members.count", "0"));
        if (count < 0 || count > ContractLimits.MAX_TEAM_MEMBERS) {
            throw new IllegalArgumentException("Ungültige Mitgliederzahl: " + count);
        }
        List<StartListMember> members = new ArrayList<>(count);
        for (int member = 0; member < count; member++) {
            String memberPrefix = prefix + "members." + member + ".";
            members.add(new StartListMember(
                    Integer.parseInt(required(values, memberPrefix + "position")),
                    values.getProperty(memberPrefix + "firstName", ""),
                    values.getProperty(memberPrefix + "lastName", ""),
                    values.getProperty(memberPrefix + "club", "")));
        }
        return members;
    }

    private static String required(Properties values, String key) {
        String value = values.getProperty(key);
        if (value == null) {
            throw new IllegalArgumentException("Fehlender Eintrag: " + key);
        }
        return value;
    }
}
