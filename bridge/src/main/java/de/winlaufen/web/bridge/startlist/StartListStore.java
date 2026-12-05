package de.winlaufen.web.bridge.startlist;

import de.winlaufen.web.bridge.config.BridgeConfigStore;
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
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Holds the one start list the bridge currently works with and keeps it across restarts.
 *
 * <p>The store offers {@link #current()} and {@link #replace(StartListImport)}, and for the
 * operator's new competition {@link #restart(StartListImport)}. A start list is a whole stock,
 * never a patch. Since #158 it is built from up to two files, the last WinLaufen export and the
 * last competition file (WTK): an import replaces the previous file of its kind completely, and
 * the published list is rebuilt from both files ({@link StartListMerge}). Within one kind a bib
 * of an earlier file therefore never survives into a later one.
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
    static final String FILE_VERSION = "2";

    /** The format before #158: a single export. Still read, then written as version 2. */
    static final String FILE_VERSION_SINGLE = "1";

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
     * Adopts {@code parsed} as the new file of its kind and gives the rebuilt start list the next
     * generation.
     *
     * <p>An export replaces the previous export, a competition file the previous competition file;
     * the other kind stays. The published entries are rebuilt from both ({@link StartListMerge}).
     * The generation rises by exactly one per adopted import, whatever its kind.
     *
     * <p>Synchronised so that two concurrent imports cannot receive the same generation or
     * interleave their writes.
     *
     * @return the adopted start list
     * @throws StartListFormatException if the result violates a canonical rule, for example a bib
     *                                  appearing twice in the same class
     * @throws IOException              if it could not be persisted; the previous start list stays
     *                                  in force
     */
    public synchronized CanonicalStartList replace(StartListImport parsed) throws IOException {
        StartListFile file = StartListFile.of(parsed, clock.instant());
        List<StartListFile> files = new ArrayList<>();
        for (StartListFile kept : current.get().files()) {
            if (kept.isExport() != file.isExport()) {
                files.add(kept);
            }
        }
        files.add(file);
        CanonicalStartList next = build(current.get().generation() + 1, parsed.source(),
                parsed.sourceLabel(), files);
        write(next);
        current.set(next);
        listeners.forEach(listener -> listener.accept(next));
        return next;
    }

    /**
     * #166: the start list of a new competition, the one time the store is emptied on purpose.
     *
     * <p>The operator's statement "a new competition starts" discards the previous start list with
     * the previous results, both files of #158 included. Without a new file the store is empty
     * again (generation 0) and the persisted file is removed; with one, the list becomes
     * generation 1. The bridge begins a new stream with this step, and generations are only
     * comparable within one stream.
     *
     * <p>All-or-nothing like {@link #replace}: persisted first, current only after that.
     *
     * @param parsed the start list of the new competition, or {@code null} for none
     * @return the start list now in force
     * @throws IOException if it could not be persisted; the previous start list stays in force
     */
    public synchronized CanonicalStartList restart(StartListImport parsed) throws IOException {
        CanonicalStartList next;
        if (parsed == null) {
            next = CanonicalStartList.empty();
            Files.deleteIfExists(path);
        } else {
            next = build(1, parsed.source(), parsed.sourceLabel(),
                    List.of(StartListFile.of(parsed, clock.instant())));
            write(next);
        }
        current.set(next);
        listeners.forEach(listener -> listener.accept(next));
        return next;
    }

    /** The start list built from {@code files}, at most one of each kind. */
    private static CanonicalStartList build(long generation, StartListSource source,
                                            String sourceLabel, List<StartListFile> files) {
        StartListFile export = null;
        StartListFile wtk = null;
        for (StartListFile file : files) {
            if (file.isExport()) {
                export = file;
            } else {
                wtk = file;
            }
        }
        StartListMerge.Result merged = StartListMerge.merge(export, wtk);
        return new CanonicalStartList(generation, source, sourceLabel, merged.entries(), files,
                wtk == null ? null : wtk.competitionInfo(), merged.deviations());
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
        values.setProperty("files.count", Integer.toString(list.files().size()));
        for (int index = 0; index < list.files().size(); index++) {
            StartListFile file = list.files().get(index);
            String prefix = "files." + index + ".";
            values.setProperty(prefix + "source", file.source().name());
            values.setProperty(prefix + "sourceLabel", file.sourceLabel());
            values.setProperty(prefix + "importedAt", file.importedAt().toString());
            if (file.competitionInfo() != null) {
                values.setProperty(prefix + "competitionInfo",
                        ContractJson.write(file.competitionInfo()));
            }
            writeEntries(values, prefix, file.entries());
        }
        writeAtomically(values);
    }

    private static void writeEntries(Properties values, String filePrefix,
                                     List<StartListEntry> entries) {
        values.setProperty(filePrefix + "entries.count", Integer.toString(entries.size()));
        for (int index = 0; index < entries.size(); index++) {
            StartListEntry entry = entries.get(index);
            String prefix = filePrefix + "entries." + index + ".";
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
            List<StartListFile> files = new ArrayList<>();
            if (FILE_VERSION_SINGLE.equals(version)) {
                // Before #158: one export; its import time is the time the file was written.
                files.add(new StartListFile(source, sourceLabel,
                        Files.getLastModifiedTime(path).toInstant(), readEntries(values, ""), null));
            } else if (FILE_VERSION.equals(version)) {
                int count = Integer.parseInt(required(values, "files.count"));
                if (count < 0 || count > 2) {
                    throw new IllegalArgumentException("Ungültige Dateizahl: " + count);
                }
                for (int index = 0; index < count; index++) {
                    String prefix = "files." + index + ".";
                    String info = values.getProperty(prefix + "competitionInfo");
                    files.add(new StartListFile(
                            StartListSource.valueOf(required(values, prefix + "source")),
                            values.getProperty(prefix + "sourceLabel", ""),
                            Instant.parse(required(values, prefix + "importedAt")),
                            readEntries(values, prefix),
                            info == null ? null : ContractJson.readCompetitionInfo(info)));
                }
            } else {
                throw new IllegalArgumentException("Unbekannte Dateiversion: " + version);
            }
            if (generation == 0 && files.isEmpty()) {
                return CanonicalStartList.empty();
            }
            return build(generation, source, sourceLabel, files);
        } catch (IllegalArgumentException | DateTimeParseException
                 | com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IOException("Gespeicherte Startliste in " + path + " ist unbrauchbar: "
                    + ex.getMessage(), ex);
        }
    }

    private static List<StartListEntry> readEntries(Properties values, String filePrefix) {
        int count = Integer.parseInt(required(values, filePrefix + "entries.count"));
        if (count < 0 || count > CanonicalStartList.MAX_ENTRIES) {
            throw new IllegalArgumentException("Ungültige Teilnehmerzahl: " + count);
        }
        List<StartListEntry> entries = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            String prefix = filePrefix + "entries." + index + ".";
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
                    computed.isEmpty() ? List.of() : List.of(computed.split(","))));
        }
        return entries;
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
