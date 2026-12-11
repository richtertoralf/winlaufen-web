package de.winlaufen.web.bridge.state;

import de.winlaufen.web.bridge.source.winlaufen.ResultBlock;
import de.winlaufen.web.contract.CanonicalState;
import de.winlaufen.web.contract.ClockSample;
import de.winlaufen.web.contract.CompetitionTimeOffset;
import de.winlaufen.web.contract.CompetitionTimeZoneSource;
import de.winlaufen.web.contract.TimeReference;
import de.winlaufen.web.contract.ClassSnapshot;
import de.winlaufen.web.contract.Competition;
import de.winlaufen.web.contract.CompetitionClass;
import de.winlaufen.web.contract.ContractJson;
import de.winlaufen.web.contract.CurrentFinish;
import de.winlaufen.web.contract.FinishHint;
import de.winlaufen.web.contract.FinishHistory;
import de.winlaufen.web.contract.PresentationConfig;
import de.winlaufen.web.contract.SourceHealth;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * The single canonical, output-neutral competition state of the bridge.
 *
 * <p>Every accepted update produces a new immutable snapshot with a monotonically increasing
 * {@code sourceRevision}. Values are stored exactly as the source supplied them; only structural
 * contract limits are enforced, so that an adopted state is always publishable.
 */
public final class CanonicalStateStore {

    private static final System.Logger LOG = System.getLogger(CanonicalStateStore.class.getName());

    /** Header of the start-number column, the key for new rows of a table (#104). */
    private static final String START_NUMBER = "StNr";
    private static final String RANK = "Rang";

    private final AtomicReference<CanonicalSnapshot> current;
    private final List<Consumer<CanonicalSnapshot>> listeners = new CopyOnWriteArrayList<>();
    private final TimeReference reference;
    /** Both values change together, from Bridge Control (#23); a sample never mixes them. */
    private record Zone(String id, CompetitionTimeZoneSource source) {
        static Zone of(String configuredZoneId) {
            return configuredZoneId != null
                    ? new Zone(configuredZoneId, CompetitionTimeZoneSource.CONFIGURED)
                    : new Zone(CompetitionTimeZoneSource.APPLICATION_DEFAULT_ZONE,
                            CompetitionTimeZoneSource.APPLICATION_DEFAULT);
        }
    }

    private volatile Zone zone;
    private long clockSampleRevision;

    /**
     * @param configuredZoneId the organiser's competition time zone, or {@code null} when none was
     *                         configured — then Sprecher-Web's own default for WinLaufen applies
     *                         and every sample says so
     */
    public CanonicalStateStore(PresentationConfig presentation, String configuredZoneId) {
        this(presentation, TimeReference.systemClock(), configuredZoneId);
    }

    /** Test seam: makes the measurement deterministic without touching the machine's clock. */
    public CanonicalStateStore(PresentationConfig presentation, TimeReference reference,
                               String configuredZoneId) {
        this.reference = reference;
        this.zone = Zone.of(configuredZoneId);
        current = new AtomicReference<>(new CanonicalSnapshot(0, new CanonicalState(SourceHealth.DISCONNECTED, null, null,
                null, null, null, FinishHistory.empty()), presentation));
    }

    public CanonicalSnapshot get() {
        return current.get();
    }

    /** The zone in which the competition time is read, as it is actually being used right now. */
    public String competitionTimeZone() {
        return zone.id();
    }

    /**
     * Changes the competition time zone without a restart; it applies from the next clock
     * telegram on. {@code null} returns to Sprecher-Web's own default for WinLaufen.
     */
    public void competitionTimeZone(String configuredZoneId) {
        zone = Zone.of(configuredZoneId);
    }

    /** Whether that zone was configured or only taken from this machine. */
    public CompetitionTimeZoneSource competitionTimeZoneSource() {
        return zone.source();
    }

    /** @return a handle that removes the listener again; used by the output target manager. */
    public AutoCloseable addListener(Consumer<CanonicalSnapshot> listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    public synchronized void presentation(PresentationConfig value) {
        CanonicalSnapshot old = current.get();
        publish(old.sourceRevision() + 1, old.state(), value);
    }

    public synchronized void health(SourceHealth value) {
        CanonicalSnapshot old = current.get();
        if (old.state().sourceHealth() == value) {
            return;
        }
        publish(old.sourceRevision() + 1,
                new CanonicalState(value, old.state().clock(), old.state().competition(),
                        old.state().currentFinish(), old.state().message(), old.state().clockSample(),
                        old.state().finishHistory(), old.state().competitionCleared()),
                old.presentation());
    }

    /**
     * A recognised WinLaufen clock telegram, and the only place a clock sample is created.
     *
     * <p>The instant is read before the lock is taken, so the measurement belongs to the moment the
     * telegram arrived and not to whenever this store happened to become free. Every telegram
     * produces a sample, including one that repeats the current value: that repetition is a real
     * observation of the source even though the competition time did not move.
     */
    public void clock(String value) {
        Instant at = reference.now();
        applyClock(value, at);
    }

    private synchronized void applyClock(String value, Instant at) {
        CanonicalSnapshot old = current.get();
        Zone used = zone;
        ClockSample sample = new ClockSample(++clockSampleRevision, value, used.id(),
                used.source(), at.toString(),
                CompetitionTimeOffset.differenceMillis(value, used.id(), at),
                reference.status(), reference.source());
        publish(old.sourceRevision() + 1,
                new CanonicalState(SourceHealth.CONNECTED, value, old.state().competition(),
                        old.state().currentFinish(), old.state().message(), sample, old.state().finishHistory(),
                        old.state().competitionCleared()),
                old.presentation());
    }

    /**
     * #115: WinLaufen delivers no clock (any more). The competition time becomes unavailable
     * instead of standing still, and so does its measurement: a difference nobody measures any
     * more is not shown as if it were current. The next telegram brings both back.
     */
    public synchronized void clockUnavailable() {
        CanonicalSnapshot old = current.get();
        if (old.state().clock() == null && old.state().clockSample() == null) {
            return;
        }
        publish(old.sourceRevision() + 1,
                new CanonicalState(old.state().sourceHealth(), null, old.state().competition(),
                        old.state().currentFinish(), old.state().message(), null,
                        old.state().finishHistory(), old.state().competitionCleared()),
                old.presentation());
    }

    public synchronized void message(String value) {
        CanonicalSnapshot old = current.get();
        publish(old.sourceRevision() + 1,
                new CanonicalState(old.state().sourceHealth(), old.state().clock(),
                        old.state().competition(), old.state().currentFinish(), value,
                        old.state().clockSample(), old.state().finishHistory(),
                        old.state().competitionCleared()),
                old.presentation());
    }

    /**
     * #166: the operator starts a new competition in Bridge Control. The competition, the pointer
     * into it, the finish hints and the server message of the previous one are discarded; the
     * connection to WinLaufen, its clock and the presentation stay. {@code competitionCleared}
     * tells every live server that the empty competition is meant, until WinLaufen sends the first
     * result block. The new history starts at zero: the caller begins a new stream with it.
     */
    public synchronized void newCompetition() {
        CanonicalSnapshot old = current.get();
        publish(old.sourceRevision() + 1,
                new CanonicalState(old.state().sourceHealth(), old.state().clock(), null, null, null,
                        old.state().clockSample(), FinishHistory.empty(), true),
                old.presentation());
    }

    /**
     * Adopts one complete class snapshot. Snapshots of the other classes are retained only while
     * the competition structure is unchanged, exactly as the pre-modular store behaved; the same
     * holds for the round tables of every class. The finish hints go only with a recognized
     * competition change (#160, #254).
     */
    public synchronized void result(ResultBlock block) {
        CanonicalSnapshot old = current.get();
        long revision = old.sourceRevision() + 1;
        Competition prior = old.state().competition();
        boolean sameType = prior != null && prior.type().equals(block.competitionType());
        boolean sameMode = prior != null && prior.evaluationMode() == block.evaluationMode();
        boolean sameClasses = prior != null
                && prior.classes().size() == block.classNames().length
                && Arrays.equals(prior.classes().stream().map(CompetitionClass::name).toArray(String[]::new),
                        block.classNames());
        // Tables are kept by class index, so they survive only an unchanged structure.
        boolean sameCompetition = sameType && sameMode && sameClasses;
        // #254: a competition change is recognized, never guessed. WinLaufen switches the evaluation
        // mode within the running competition and then sends a new class list; that is no change.
        boolean competitionChanged = prior != null && (!sameType || (sameMode && !sameClasses));
        ClassSnapshot incoming = new ClassSnapshot(revision, block.headers(), block.rows(), block.roundOrHeat());
        if (sameCompetition && isTableOfAnotherClass(prior, block.classIndex(), incoming)) {
            LOG.log(System.Logger.Level.WARNING, "Ergebnistabelle verworfen: Klasse " + block.classIndex()
                    + " (" + block.classNames()[block.classIndex()] + "), Runde " + block.roundOrHeat()
                    + ", die Startnummern gehören zu einer anderen Klasse (#222)");
            return;
        }
        if (sameCompetition && isCorrection(prior.classes().get(block.classIndex()), incoming)) {
            correction(old, prior, block.classIndex(), incoming);
            return;
        }

        List<CompetitionClass> classes = new ArrayList<>(block.classNames().length);
        for (int index = 0; index < block.classNames().length; index++) {
            CompetitionClass previous = sameCompetition ? prior.classes().get(index) : null;
            ClassSnapshot snapshot = previous == null ? null : previous.snapshot();
            List<ClassSnapshot> rounds = previous == null ? List.of() : previous.rounds();
            if (index == block.classIndex()) {
                snapshot = incoming;
                rounds = withRound(rounds, snapshot);
            }
            classes.add(new CompetitionClass(index, block.classNames()[index],
                    block.roundsOrTeamSize()[index], snapshot, rounds));
        }
        Competition competition = new Competition(block.competitionType(), block.evaluationMode(),
                classes.size(), block.winSpringenPosition(), block.roundOrHeat(), classes);

        ClassSnapshot addressed = classes.get(block.classIndex()).snapshot();
        ClassSnapshot previous = sameCompetition
                ? roundTable(prior.classes().get(block.classIndex()).rounds(), block.roundOrHeat()) : null;
        String className = block.classNames()[block.classIndex()];
        FinishHistory history = old.state().finishHistory();
        if (competitionChanged) {
            // #160: the hints of the replaced competition go with its tables. The sequence keeps
            // counting within this stream, so a reader holding the last sequence it saw finds the
            // next hint right after it instead of a counter that went backwards.
            history = new FinishHistory(history.lastSequence(), List.of());
        }
        // #104: a confirmed time can stay without a block of its own (observed once, condition
        // unknown), and a block in a connection gap is lost entirely; either way a new row shows
        // up only in a later table. Such rows get
        // their own hint, marked as observed, before the unchanged pointer hint.
        for (int row : newRows(previous, addressed, block.currentFinishIndex())) {
            history = history.append(revision, block.classIndex(), className, row, addressed.headers(),
                    addressed.rows().get(row), block.roundOrHeat(), FinishHint.TABLE_NEW);
        }
        // A pointer of -1 points to no row: an empty table (WinLaufen after "n" in a DSV sprint,
        // WinSpringen in a trial round). The table counts, but nobody finished. #225: a pointer to
        // a row that the previous table of this class and round already held unchanged, and whose
        // start number already had a hint there, moves the current finish but gives no hint,
        // because nobody finished again (WinLaufen after "d", WinSpringen when a row is confirmed
        // again).
        boolean pointer = block.currentFinishIndex() >= 0;
        if (pointer && !(pointsToUnchangedRow(previous, addressed, block.currentFinishIndex())
                && hadHint(history, block.classIndex(), block.roundOrHeat(),
                        addressed.rows().get(block.currentFinishIndex()).get(addressed.headers().indexOf(START_NUMBER))))) {
            history = history.append(revision, block.classIndex(), className, block.currentFinishIndex(),
                    addressed.headers(),
                    block.currentFinishIndex() < addressed.rows().size()
                            ? addressed.rows().get(block.currentFinishIndex()) : List.of(),
                    block.roundOrHeat(), FinishHint.POINTER);
        }
        publish(revision,
                new CanonicalState(old.state().sourceHealth(), old.state().clock(), competition,
                        pointer ? new CurrentFinish(block.classIndex(), block.currentFinishIndex(), revision)
                                : old.state().currentFinish(),
                        old.state().message(), old.state().clockSample(), history),
                old.presentation());
    }

    /**
     * #222: after "n" or "d", WinLaufen and WinSpringen send the table of the class edited last
     * under the index of the person's class. A table counts as such when none of its start numbers
     * was ever in a table of the addressed class and all of them are in tables of other classes. A
     * class without earlier tables, or a table without a usable start number column, is never
     * rejected.
     */
    static boolean isTableOfAnotherClass(Competition prior, int classIndex, ClassSnapshot incoming) {
        Set<String> current = startNumbers(incoming);
        if (current == null || current.isEmpty()) {
            return false;
        }
        Set<String> own = new HashSet<>();
        Set<String> others = new HashSet<>();
        for (CompetitionClass item : prior.classes()) {
            for (ClassSnapshot table : item.rounds()) {
                Set<String> numbers = startNumbers(table);
                if (numbers != null) {
                    (item.index() == classIndex ? own : others).addAll(numbers);
                }
            }
        }
        return !own.isEmpty() && current.stream().noneMatch(own::contains) && others.containsAll(current);
    }

    /**
     * #206: a block for an earlier round of a class that brings no new start number corrects that
     * round, for example a time of heat 1 while heat 2 runs. Without a usable start number column
     * nothing counts as a correction, and the block is handled as before.
     */
    static boolean isCorrection(CompetitionClass item, ClassSnapshot incoming) {
        ClassSnapshot latest = item.snapshot();
        if (latest == null || latest.roundOrHeat() == null || incoming.roundOrHeat() >= latest.roundOrHeat()) {
            return false;
        }
        ClassSnapshot before = roundTable(item.rounds(), incoming.roundOrHeat());
        if (before == null) {
            return false;
        }
        Set<String> known = startNumbers(before);
        Set<String> current = startNumbers(incoming);
        return known != null && current != null && known.containsAll(current);
    }

    /**
     * #206: the corrected table replaces only its round. The class keeps showing the table of the
     * running round, the competition keeps its round, and neither the current finish nor the
     * finish hints change, because a correction is no new finish.
     */
    private void correction(CanonicalSnapshot old, Competition prior, int classIndex, ClassSnapshot incoming) {
        List<CompetitionClass> classes = new ArrayList<>(prior.classes());
        CompetitionClass item = classes.get(classIndex);
        classes.set(classIndex, new CompetitionClass(item.index(), item.name(), item.roundsOrTeamSize(),
                item.snapshot(), withRound(item.rounds(), incoming)));
        Competition competition = new Competition(prior.type(), prior.evaluationMode(), prior.classCount(),
                prior.winSpringenPosition(), prior.roundOrHeat(), classes);
        publish(incoming.sourceRevision(),
                new CanonicalState(old.state().sourceHealth(), old.state().clock(), competition,
                        old.state().currentFinish(), old.state().message(), old.state().clockSample(),
                        old.state().finishHistory()),
                old.presentation());
    }

    /** The table of {@code round} among a class's round tables, or {@code null}. */
    private static ClassSnapshot roundTable(List<ClassSnapshot> rounds, int round) {
        for (ClassSnapshot table : rounds) {
            if (table.roundOrHeat() != null && table.roundOrHeat() == round) {
                return table;
            }
        }
        return null;
    }

    /**
     * Rows of {@code after} whose start number was missing in {@code before}, the previous table of
     * the same class and round (#104). The key is the column {@code StNr} of each table's header.
     * Nothing is derived without a previous table, when a table has no such column, or when a start
     * number is empty or occurs twice; the row WinLaufen points to has its own hint already.
     */
    static List<Integer> newRows(ClassSnapshot before, ClassSnapshot after, int pointer) {
        if (before == null || after == null) {
            return List.of();
        }
        Set<String> known = startNumbers(before);
        Set<String> current = startNumbers(after);
        if (known == null || current == null) {
            return List.of();
        }
        int key = after.headers().indexOf(START_NUMBER);
        List<Integer> fresh = new ArrayList<>();
        for (int row = 0; row < after.rows().size(); row++) {
            if (row != pointer && !known.contains(after.rows().get(row).get(key).strip())) {
                fresh.add(row);
            }
        }
        return fresh;
    }

    /**
     * #225: whether the row {@code after} points to was already in {@code before}, the previous
     * table of the same class and round, with the same headers and the same values. The column
     * {@code Rang} is left out, because a change in other rows can move it. The row is found by its
     * start number; without a usable start number column, or with a pointer outside the table,
     * nothing counts as unchanged.
     */
    static boolean pointsToUnchangedRow(ClassSnapshot before, ClassSnapshot after, int pointer) {
        if (before == null || after == null || pointer < 0 || pointer >= after.rows().size()
                || !before.headers().equals(after.headers()) || startNumbers(before) == null
                || startNumbers(after) == null) {
            return false;
        }
        int key = after.headers().indexOf(START_NUMBER);
        int rank = after.headers().indexOf(RANK);
        List<String> row = after.rows().get(pointer);
        for (List<String> earlier : before.rows()) {
            if (earlier.get(key).strip().equals(row.get(key).strip())) {
                return withoutColumn(earlier, rank).equals(withoutColumn(row, rank));
            }
        }
        return false;
    }

    /** Whether a held hint of this class and round names {@code startNumber}. */
    private static boolean hadHint(FinishHistory history, int classIndex, int round, String startNumber) {
        for (FinishHint hint : history.hints()) {
            int key = hint.headers().indexOf(START_NUMBER);
            if (hint.classIndex() == classIndex && hint.roundOrHeat() != null && hint.roundOrHeat() == round
                    && key >= 0 && key < hint.row().size() && hint.row().get(key).strip().equals(startNumber.strip())) {
                return true;
            }
        }
        return false;
    }

    private static List<String> withoutColumn(List<String> row, int column) {
        if (column < 0 || column >= row.size()) {
            return row;
        }
        List<String> copy = new ArrayList<>(row);
        copy.remove(column);
        return copy;
    }

    /** The start numbers of a table, or {@code null} when they cannot serve as a key. */
    private static Set<String> startNumbers(ClassSnapshot table) {
        int key = table.headers().indexOf(START_NUMBER);
        if (key < 0) {
            return null;
        }
        Set<String> numbers = new HashSet<>();
        for (List<String> row : table.rows()) {
            String number = key < row.size() ? row.get(key).strip() : "";
            if (number.isEmpty() || !numbers.add(number)) {
                return null;
            }
        }
        return numbers;
    }

    /**
     * The class's round tables with {@code table} in place of the one of the same round. WinLaufen
     * sends one complete table per class and round, and a later block of a round supersedes only
     * that round — never the table of another round.
     */
    private static List<ClassSnapshot> withRound(List<ClassSnapshot> rounds, ClassSnapshot table) {
        List<ClassSnapshot> result = new ArrayList<>(rounds.size() + 1);
        for (ClassSnapshot round : rounds) {
            if (!round.roundOrHeat().equals(table.roundOrHeat())) {
                result.add(round);
            }
        }
        result.add(table);
        result.sort(Comparator.comparing(ClassSnapshot::roundOrHeat));
        return result;
    }

    private void publish(long revision, CanonicalState state, PresentationConfig presentation) {
        // Never adopt a state that could not be published over the contract afterwards.
        ContractJson.validateState(state, presentation);
        publish(new CanonicalSnapshot(revision, state, presentation));
    }

    private void publish(CanonicalSnapshot next) {
        current.set(next);
        listeners.forEach(listener -> listener.accept(next));
    }
}
