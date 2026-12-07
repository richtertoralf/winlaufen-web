package de.winlaufen.web.bridge.startlist.wtk;

import de.winlaufen.web.bridge.startlist.HeatResults;
import de.winlaufen.web.bridge.startlist.StartListEntry;
import de.winlaufen.web.bridge.startlist.StartListFormatException;
import de.winlaufen.web.bridge.startlist.StartListImport;
import de.winlaufen.web.bridge.startlist.StartListSource;
import de.winlaufen.web.contract.ContractLimits;
import de.winlaufen.web.contract.StartListMember;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds the start list of the current competition from a WinLaufen competition file (#158).
 *
 * <p>The file stores participants, start numbers and the start areas, but not the class shown in
 * the export, the start time or the course of a participant. WinLaufen derives them when it
 * shows or exports a list; this class derives them by the same rules, each one verified against
 * WinLaufen exports (documented in {@code docs/WINLAUFEN_PROTOCOL.md}). Such values are marked in
 * {@link StartListEntry#computed()}.
 *
 * <p>Only verified cases are calculated. Anything else stays empty rather than estimated: a start
 * mode not covered, a pursuit outside class-wise draws or whose base competition has an
 * unverified penalty kind or timing precision, a participant marked as not started, given up or
 * disqualified there.
 *
 * <p>For a pursuit the start time is the start of the area plus the gap in the base competition.
 * The bridge uses the base competition's run times for this one purpose only; it does not
 * calculate or publish results or ranks.
 */
public final class WtkStartList {

    private static final String ALL_CLASSES = "Alle Klassen";
    private static final String PURSUIT = "Jagdstart";
    private static final String CLASS_WISE = "klassenweise";
    private static final Pattern GROUPS = Pattern.compile("(\\d+)er Gruppen");
    private static final Pattern CLOCK = Pattern.compile("(\\d{1,2}):(\\d{2}):(\\d{2})(?:\\.(\\d{1,3}))?");

    /**
     * Timing precision of the base competition: index → unit of the run time in milliseconds.
     * Verified: 0 "Sekunden - Sekunden", 1 "Zehntel - Zehntel", 2 "Hundertstel - Zehntel",
     * 3 "Hundertstel - Hundertstel". The thousandths levels are not verified.
     */
    private static final Map<Integer, Integer> PRECISION_UNIT_MS = Map.of(0, 1000, 1, 100, 2, 100, 3, 10);

    private final WtkFile file;
    private final int current;
    private final List<String> notes = new ArrayList<>();
    /** #189: a competition with heats (technique sprint, alpine forms). */
    private final boolean heats;
    /** Recorded start times per heat (1 to 4) of a competition with heats; empty otherwise. */
    private final Map<Integer, Map<Integer, String>> recordedHeats = new TreeMap<>();

    private WtkStartList(WtkFile file) {
        this.file = file;
        this.current = file.currentCompetition();
        // #189: position [21] is in every file with default times and is read only for the
        // competition types with heats (verified against exports for each).
        this.heats = HeatResults.HEAT_COMPETITIONS.contains(file.competitionType(current));
        if (heats) {
            for (int heat = 1; heat <= ContractLimits.MAX_HEATS; heat++) {
                recordedHeats.put(heat, recordedStarts(file.startProtocol(current), heat));
            }
        }
    }

    /**
     * Reads {@code data} as a competition file and builds the start list of its current
     * competition, with the tender data.
     *
     * @throws StartListFormatException if the file is not a readable competition file or yields
     *                                  no participant with a start number
     */
    public static StartListImport parse(byte[] data, String fileName) {
        WtkFile file = new WtkFile(WtkReader.read(data));
        WtkStartList builder = new WtkStartList(file);
        List<StartListEntry> entries = builder.entries();
        if (entries.isEmpty()) {
            throw new StartListFormatException("Wettkampfdatei enthält im aktuellen Wettkampf "
                    + "keine Teilnehmer mit Startnummer und Klasse"
                    + (builder.notes.isEmpty() ? "" : " (" + String.join(" ", builder.notes) + ")"));
        }
        return new StartListImport(StartListSource.IMPORT_WTK, fileName == null ? "" : fileName,
                entries, "WTK", WtkCompetitionInfo.read(file), builder.notes,
                builder.recordedHeats());
    }

    /** #199: the heats, from 0, with at least one recorded start time; empty without heats. */
    private Set<Integer> recordedHeats() {
        Set<Integer> heats = new HashSet<>();
        recordedHeats.forEach((heat, times) -> {
            if (times.values().stream().anyMatch(time -> !time.isEmpty())) {
                heats.add(heat - 1);
            }
        });
        return heats;
    }

    // --- Entries -------------------------------------------------------------------------------

    private List<StartListEntry> entries() {
        Map<Object, List<Object>> people = file.participantsById();
        Map<Object, List<Object>> assignment = file.assignment(current);
        List<StartListEntry> entries = new ArrayList<>();
        int withoutClass = 0;
        Map<String, Long> pursuitTimes = pursuitStartTimes(people, assignment);
        // #189: in a competition with heats, startTime is the one of heat 1.
        Map<Integer, String> recorded = heats ? recordedHeats.get(1)
                : recordedStarts(file.startProtocol(current));
        for (Map.Entry<Object, List<Object>> person : people.entrySet()) {
            List<Object> slot = assignment.get(person.getKey());
            if (slot == null || isTeamMember(slot)) {
                continue;
            }
            int bib = WtkFile.intAt(slot, 1);
            if (bib <= 0) {
                continue;
            }
            List<Object> values = person.getValue();
            Area area = area(current, values);
            if (area == null) {
                withoutClass++;
                continue;
            }
            String startTime;
            if (recorded.containsKey(bib)) {
                startTime = recorded.get(bib);
            } else if (area.isPursuit()) {
                Long seconds = pursuitTimes.get(String.valueOf(person.getKey()));
                startTime = seconds == null ? "" : clock(seconds);
            } else {
                startTime = startTime(area.row(), bib);
            }
            entries.add(entry(Integer.toString(bib), area, startTime, !recorded.containsKey(bib),
                    WtkFile.text(values, 0), WtkFile.text(values, 1), WtkFile.text(values, 3),
                    WtkFile.text(values, 2), WtkFile.text(values, 5), WtkFile.text(values, 4),
                    WtkFile.text(values, NATION), "", List.of()));
        }
        entries.addAll(teams(people, assignment, recorded));
        if (withoutClass > 0) {
            notes.add(withoutClass + (withoutClass == 1 ? " Teilnehmer ohne passende Klasse wurde"
                    : " Teilnehmer ohne passende Klasse wurden") + " nicht übernommen.");
        }
        entries.sort(Comparator.comparingInt(entry -> bibOrder(entry.bib())));
        return entries;
    }

    /**
     * The nation of a participant in {@code [24]}. {@code [8]} is the FIS code, observed with
     * WinLaufen 21.0 (a file with invented FIS codes and nation {@code GER}).
     */
    static final int NATION = 13;

    private static int bibOrder(String bib) {
        try {
            return Integer.parseInt(bib);
        } catch (NumberFormatException ex) {
            return Integer.MAX_VALUE;
        }
    }

    /** @param startComputed whether a start time is derived, not taken over from the protocol */
    private StartListEntry entry(String bib, Area area, String startTime, boolean startComputed,
                                 String lastName,
                                 String firstName, String club, String association,
                                 String birthYear, String gender, String nation, String teamName,
                                 List<StartListMember> members) {
        List<String> computed = new ArrayList<>(List.of("className"));
        if (startComputed && !startTime.isEmpty()) {
            computed.add("startTime");
        }
        String course = area.course();
        if (!course.isEmpty()) {
            computed.add("course");
        }
        List<String> heatStartTimes = new ArrayList<>();
        boolean heatComputed = false;
        if (heats) {
            int number = Integer.parseInt(bib);
            for (int heat = 1; heat <= ContractLimits.MAX_HEATS; heat++) {
                Map<Integer, String> recorded = recordedHeats.get(heat);
                if (recorded.containsKey(number)) {
                    heatStartTimes.add(recorded.get(number));
                } else {
                    Long seconds = plannedStartSeconds(area.row(), number, heatFirstStart(area.row(), heat));
                    heatStartTimes.add(seconds == null ? "" : clock(seconds));
                    heatComputed |= seconds != null;
                }
            }
            if (heatStartTimes.stream().allMatch(String::isEmpty)) {
                heatStartTimes.clear();
            }
        }
        if (heatComputed && !heatStartTimes.isEmpty()) {
            computed.add("heatStartTimes");
        }
        return new StartListEntry(bib, area.className(), startTime, lastName, firstName, club,
                association, course, birthYear, gender, nation, teamName, members, computed,
                heatStartTimes);
    }

    /**
     * The first start of a heat in a start area (#189): heat 1 from {@code [5][2]} as for every
     * competition, heats 2 to 4 from {@code [21]}. {@code [21]} is in every competition file with
     * default times and is read only for a competition with heats.
     */
    private static String heatFirstStart(List<Object> row, int heat) {
        if (heat == 1) {
            return WtkFile.text(WtkFile.list(WtkFile.at(row, 5)), 2);
        }
        return WtkFile.text(WtkFile.list(WtkFile.at(row, 21)), heat - 2);
    }

    /** A relay member belongs to a team; its slot names the team instead of 0. */
    private static boolean isTeamMember(List<Object> slot) {
        Object team = WtkFile.at(slot, 0);
        if (team instanceof Number number) {
            return number.intValue() != 0;
        }
        return team instanceof String text && !text.isBlank();
    }

    /** Relay teams: one entry per team, members in leg order. */
    private List<StartListEntry> teams(Map<Object, List<Object>> people,
                                       Map<Object, List<Object>> assignment,
                                       Map<Integer, String> recorded) {
        List<StartListEntry> entries = new ArrayList<>();
        for (Object item : file.teams()) {
            List<Object> team = WtkFile.list(item);
            int bib = WtkFile.intAt(team, 5);
            if (bib <= 0) {
                continue;
            }
            String teamId = WtkFile.text(team, 10);
            Map<Integer, StartListMember> members = new TreeMap<>();
            for (Map.Entry<Object, List<Object>> slot : assignment.entrySet()) {
                if (teamId.equals(WtkFile.text(slot.getValue(), 0))) {
                    List<Object> person = people.get(slot.getKey());
                    int leg = WtkFile.intAt(slot.getValue(), 1);
                    if (person != null && leg > 0) {
                        members.put(leg, new StartListMember(leg, WtkFile.text(person, 1),
                                WtkFile.text(person, 0), WtkFile.text(person, 3)));
                    }
                }
            }
            Area area = classByName(current, WtkFile.text(team, 3));
            if (area == null) {
                notes.add("Mannschaft " + bib + " ohne passende Klasse wurde nicht übernommen.");
                continue;
            }
            String startTime = recorded.containsKey(bib) ? recorded.get(bib)
                    : startTime(area.row(), bib);
            entries.add(entry(Integer.toString(bib), area, startTime, !recorded.containsKey(bib),
                    "", "", "",
                    WtkFile.text(team, 1), "", "", "", WtkFile.text(team, 0),
                    List.copyOf(members.values())));
        }
        return entries;
    }

    // --- Class and start area ------------------------------------------------------------------

    /** The start area of a participant and the class shown for it, or {@code null} for none. */
    private record Area(List<Object> row, String className) {

        boolean isPursuit() {
            return PURSUIT.equals(WtkFile.text(WtkFile.list(WtkFile.at(row, 5)), 0));
        }

        String course() {
            Object value = WtkFile.at(row, 11);
            return value instanceof BigDecimal decimal ? decimal.toPlainString() : "";
        }
    }

    /**
     * The class row of a participant: the first row whose gender matches and whose age range
     * contains the age in the season. Which area and class name follow from it depends on the
     * draw mode of the competition.
     */
    private Area area(int competition, List<Object> person) {
        List<Object> classRow = classRow(competition, person);
        String mode = file.drawMode(competition);
        if ("klassenunabhängig".equals(mode)) {
            return new Area(file.allClassesRow(competition), ALL_CLASSES);
        }
        if (CLASS_WISE.equals(mode)) {
            return classRow == null ? null : new Area(classRow, classRowName(classRow));
        }
        if ("klassenübergreifend".equals(mode)) {
            if (classRow == null) {
                return null;
            }
            int category = WtkFile.intAt(WtkFile.list(WtkFile.at(classRow, 0)), 1);
            for (Object item : file.categories(competition)) {
                List<Object> row = WtkFile.list(item);
                if (category != 0 && WtkFile.intAt(WtkFile.list(WtkFile.at(row, 0)), 0) == category) {
                    return new Area(row, classRowName(row));
                }
            }
            return null;
        }
        return null;
    }

    private List<Object> classRow(int competition, List<Object> person) {
        String gender = WtkFile.text(person, 4);
        Integer birthYear = WtkFile.integer(WtkFile.at(person, 5));
        if (birthYear == null) {
            return null;
        }
        int age = file.season() - birthYear;
        for (Object item : file.classes(competition)) {
            List<Object> row = WtkFile.list(item);
            List<Object> range = WtkFile.list(WtkFile.at(row, 0));
            List<Object> name = WtkFile.list(WtkFile.at(row, 4));
            if (gender.equals(WtkFile.text(name, 0)) && WtkFile.intAt(range, 2) <= age
                    && age <= WtkFile.intAt(range, 3)) {
                return row;
            }
        }
        return null;
    }

    private Area classByName(int competition, String className) {
        for (Object item : file.classes(competition)) {
            List<Object> row = WtkFile.list(item);
            if (!className.isEmpty() && className.equals(classRowName(row))) {
                return new Area(row, className);
            }
        }
        return null;
    }

    private static String classRowName(List<Object> row) {
        return WtkFile.text(WtkFile.list(WtkFile.at(row, 4)), 1);
    }

    // --- Start times ---------------------------------------------------------------------------

    /**
     * Start time from the start area: first start plus a multiple of the interval. The multiple
     * is {@code bib − from} for single starts, divided by two for double starts, by n for groups
     * of n, and zero for a mass start. "To" does not limit it. Empty for any other mode.
     */
    static String startTime(List<Object> row, int bib) {
        Long seconds = plannedStartSeconds(row, bib);
        return seconds == null ? "" : clock(seconds);
    }

    private static Long plannedStartSeconds(List<Object> row, int bib) {
        return plannedStartSeconds(row, bib, WtkFile.text(WtkFile.list(WtkFile.at(row, 5)), 2));
    }

    /** As above with {@code firstStart} as the first start, for the heats of #189. */
    private static Long plannedStartSeconds(List<Object> row, int bib, String firstStart) {
        List<Object> start = WtkFile.list(WtkFile.at(row, 5));
        String mode = WtkFile.text(start, 0);
        Long first = seconds(firstStart);
        if (first == null) {
            return null;
        }
        if ("Massenstart".equals(mode)) {
            return first;
        }
        int size;
        if ("Einzelstart".equals(mode)) {
            size = 1;
        } else if ("Doppelstart".equals(mode)) {
            size = 2;
        } else {
            Matcher groups = GROUPS.matcher(mode);
            if (!groups.matches()) {
                return null;
            }
            size = Integer.parseInt(groups.group(1));
        }
        Long interval = seconds(WtkFile.text(start, 1));
        if (interval == null || size <= 0) {
            return null;
        }
        int from = WtkFile.intAt(WtkFile.list(WtkFile.at(row, 1)), 1);
        return first + Math.floorDiv(bib - from, size) * interval;
    }

    /**
     * Pursuit start times by participant id, for every pursuit area of the current competition.
     *
     * <p>Run time in the base competition = finish time − start time, the recorded start if there
     * is one, else the planned one; plus misses × penalty seconds for penalty minutes. The base
     * competition's precision cuts the run time. The gap to the best of the same area, times the
     * area's pursuit factor, is rounded half up to whole seconds and added to the area's start.
     */
    private Map<String, Long> pursuitStartTimes(Map<Object, List<Object>> people,
                                                Map<Object, List<Object>> assignment) {
        Map<String, Long> result = new LinkedHashMap<>();
        int base = file.baseCompetition(current);
        // Verified only with class-wise draws in both competitions.
        if (base < 0 || base == current || !CLASS_WISE.equals(file.drawMode(current))
                || !CLASS_WISE.equals(file.drawMode(base))) {
            return result;
        }
        Integer unit = PRECISION_UNIT_MS.get(file.precision(base));
        Map<Object, List<Object>> baseAssignment = file.assignment(base);
        Map<Integer, Long> finish = protocol(file.finishProtocol(base));
        Map<Integer, Long> recordedStart = protocol(file.startProtocol(base));
        Map<List<Object>, Map<String, Long>> runTimes = new IdentityHashMap<>();
        for (Map.Entry<Object, List<Object>> person : people.entrySet()) {
            List<Object> slot = assignment.get(person.getKey());
            if (slot == null || isTeamMember(slot) || WtkFile.intAt(slot, 1) <= 0) {
                continue;
            }
            Area area = area(current, person.getValue());
            if (area == null || !area.isPursuit()) {
                continue;
            }
            runTimes.computeIfAbsent(area.row(), key -> new LinkedHashMap<>());
            if (unit == null) {
                continue;
            }
            List<Object> baseSlot = baseAssignment.get(person.getKey());
            int baseBib = baseSlot == null ? 0 : WtkFile.intAt(baseSlot, 1);
            Long finishMs = finish.get(baseBib);
            Area baseArea = area(base, person.getValue());
            if (baseBib <= 0 || finishMs == null || baseArea == null || baseArea.isPursuit()) {
                continue;
            }
            Long startMs = recordedStart.get(baseBib);
            if (startMs == null) {
                Long planned = plannedStartSeconds(baseArea.row(), baseBib);
                if (planned == null) {
                    continue;
                }
                startMs = planned * 1000;
            }
            Long penaltyMs = penaltyMs(baseArea.row(), base, person.getKey());
            if (penaltyMs == null) {
                continue;
            }
            long run = finishMs - startMs + penaltyMs;
            run = Math.floorDiv(run, unit) * unit;
            runTimes.get(area.row()).put(String.valueOf(person.getKey()), run);
        }
        for (Map.Entry<List<Object>, Map<String, Long>> group : runTimes.entrySet()) {
            if (group.getValue().isEmpty()) {
                continue;
            }
            List<Object> row = group.getKey();
            Long first = seconds(WtkFile.text(WtkFile.list(WtkFile.at(row, 5)), 2));
            BigDecimal factor = pursuitFactor(row);
            if (first == null || factor == null) {
                continue;
            }
            long best = group.getValue().values().stream().mapToLong(Long::longValue).min().orElseThrow();
            for (Map.Entry<String, Long> run : group.getValue().entrySet()) {
                BigDecimal gap = BigDecimal.valueOf(run.getValue() - best, 3).multiply(factor);
                long gapSeconds = gap.setScale(0, RoundingMode.HALF_UP).longValueExact();
                result.put(run.getKey(), first + gapSeconds);
            }
        }
        return result;
    }

    /** The pursuit factor of an area, at most 1 as WinLaufen accepts it; {@code null} if unusable. */
    private static BigDecimal pursuitFactor(List<Object> row) {
        Object value = WtkFile.at(row, 22);
        if (value == null) {
            return BigDecimal.ONE;
        }
        if (value instanceof BigDecimal factor && factor.signum() > 0
                && factor.compareTo(BigDecimal.ONE) <= 0) {
            return factor;
        }
        return null;
    }

    /**
     * Penalty to add to the run time. Verified: no penalty seconds (cross-country, biathlon
     * sprint whose penalty loops are part of the run time) and penalty minutes (seconds per miss
     * times the misses of all shootings). Any other penalty setting is not verified:
     * {@code null}.
     */
    private Long penaltyMs(List<Object> row, int base, Object personId) {
        List<Object> penalty = WtkFile.list(WtkFile.at(row, 2));
        int kind = WtkFile.intAt(penalty, 0);
        int seconds = WtkFile.intAt(penalty, 1);
        if (kind != 0) {
            return null;
        }
        if (seconds == 0) {
            return 0L;
        }
        int misses = 0;
        List<Object> shooting = file.shooting(base, personId);
        for (Object value : shooting) {
            String text = value == null ? "" : value.toString().strip();
            if (text.isEmpty()) {
                continue;
            }
            try {
                misses += Integer.parseInt(text);
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return (long) misses * seconds * 1000;
    }

    /**
     * The start times recorded in the start protocol of the current competition (#175), as
     * WinLaufen shows them in its start list and export: they replace the planned ones.
     *
     * <p>As observed with WinLaufen 21.0: a line without start number was taken out and does not
     * count; of several times for one start number the first line counts, not the earliest time;
     * a status ({@code n}, {@code a}, {@code d}) after a time changes nothing. A start number with
     * only a status has no start time: it maps to {@code ""}, not to the planned time. The time is
     * the text of the protocol, with tenths or hundredths as recorded.
     */
    static Map<Integer, String> recordedStarts(List<Object> protocol) {
        return recordedStarts(protocol, 0);
    }

    /**
     * As above, for one heat of a competition with heats (#189): only the lines whose heat column
     * {@code [3]} is {@code heat}. As observed with WinLaufen 21.0, every heat has its own lines,
     * so one start number has one line per heat. {@code heat} 0 takes every line.
     */
    static Map<Integer, String> recordedStarts(List<Object> protocol, int heat) {
        Map<Integer, String> times = new LinkedHashMap<>();
        Set<Integer> statusOnly = new HashSet<>();
        List<Object> bibs = WtkFile.list(WtkFile.at(protocol, 0));
        List<Object> values = WtkFile.list(WtkFile.at(protocol, 1));
        List<Object> lineHeats = WtkFile.list(WtkFile.at(protocol, 3));
        for (int index = 0; index < bibs.size(); index++) {
            if (heat > 0 && !Integer.toString(heat).equals(WtkFile.text(lineHeats, index).strip())) {
                continue;
            }
            int bib;
            try {
                bib = Integer.parseInt(WtkFile.text(bibs, index).strip());
            } catch (NumberFormatException ex) {
                continue;
            }
            String value = WtkFile.text(values, index).strip();
            if (milliseconds(value) != null) {
                times.putIfAbsent(bib, value);
            } else if (!value.isEmpty()) {
                statusOnly.add(bib);
            }
        }
        for (int bib : statusOnly) {
            times.putIfAbsent(bib, "");
        }
        return times;
    }

    /**
     * A timing protocol as bib → time in milliseconds. A bib with a status instead of a time
     * ({@code n}, {@code a}, {@code d}) or with more than one time is left out: WinLaufen gives
     * such a participant no pursuit start time, and two times are not verified.
     */
    private static Map<Integer, Long> protocol(List<Object> protocol) {
        Map<Integer, Long> times = new LinkedHashMap<>();
        Set<Integer> excluded = new HashSet<>();
        List<Object> bibs = WtkFile.list(WtkFile.at(protocol, 0));
        List<Object> values = WtkFile.list(WtkFile.at(protocol, 1));
        for (int index = 0; index < bibs.size(); index++) {
            String bibText = WtkFile.text(bibs, index).strip();
            if (bibText.isEmpty()) {
                continue;
            }
            int bib;
            try {
                bib = Integer.parseInt(bibText);
            } catch (NumberFormatException ex) {
                continue;
            }
            String value = WtkFile.text(values, index).strip();
            Long ms = milliseconds(value);
            if (ms == null) {
                if (!value.isEmpty()) {
                    excluded.add(bib);
                }
                continue;
            }
            if (times.put(bib, ms) != null) {
                excluded.add(bib);
            }
        }
        excluded.forEach(times::remove);
        return times;
    }

    // --- Time helpers --------------------------------------------------------------------------

    /** {@code HH:MM:SS} as seconds of the day, {@code MM:SS} as seconds; {@code null} otherwise. */
    static Long seconds(String text) {
        String value = text == null ? "" : text.strip();
        String[] parts = value.split(":");
        try {
            if (parts.length == 3) {
                return Long.parseLong(parts[0]) * 3600 + Long.parseLong(parts[1]) * 60
                        + Long.parseLong(parts[2]);
            }
            if (parts.length == 2) {
                return Long.parseLong(parts[0]) * 60 + Long.parseLong(parts[1]);
            }
        } catch (NumberFormatException ex) {
            return null;
        }
        return null;
    }

    /** {@code HH:MM:SS[.fff]} as milliseconds of the day; {@code null} for anything else. */
    static Long milliseconds(String text) {
        Matcher matcher = CLOCK.matcher(text);
        if (!matcher.matches()) {
            return null;
        }
        String fraction = matcher.group(4) == null ? "" : matcher.group(4);
        long ms = fraction.isEmpty() ? 0 : Long.parseLong((fraction + "00").substring(0, 3));
        return (Long.parseLong(matcher.group(1)) * 3600 + Long.parseLong(matcher.group(2)) * 60
                + Long.parseLong(matcher.group(3))) * 1000 + ms;
    }

    static String clock(long seconds) {
        long value = Math.floorMod(seconds, 86_400L);
        return String.format("%02d:%02d:%02d", value / 3600, value % 3600 / 60, value % 60);
    }
}
