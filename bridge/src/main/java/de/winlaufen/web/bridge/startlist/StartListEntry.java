package de.winlaufen.web.bridge.startlist;

import de.winlaufen.web.contract.ContractLimits;
import de.winlaufen.web.contract.StartListMember;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * One participant entry of a start list, carrying the values the source delivered.
 *
 * <p>The field names map to the known WinLaufen export columns: {@code bib} is {@code StNr},
 * {@code className} is {@code Klasse}, {@code startTime} is {@code Startzeit}, {@code lastName}
 * is {@code Name}, {@code firstName} is {@code Vorname}, {@code club} is {@code Verein},
 * {@code association} is {@code Verband}, {@code course} is {@code Strecke}, {@code birthYear}
 * is {@code Jahrgang}, {@code gender} is {@code Geschlecht} and {@code nation} is {@code Nation}.
 *
 * <p>A relay export yields one entry per team (#74): {@code teamName} is its {@code Name} column,
 * {@code members} its numbered column groups {@code Vorname n}, {@code Name n}, {@code Verein n}
 * with {@code n} as the position, and {@code lastName} and {@code firstName} stay empty. An
 * individual entry has an empty {@code teamName} and no members.
 *
 * <p>Deliberate limits of this record:
 *
 * <ul>
 *   <li>There is no participant identifier. The source supplies none, so none is invented — not
 *       from the row position, not as a generated id, not as a hash of the attributes.</li>
 *   <li>{@code bib} stays text. {@code 0012}, {@code 12} and {@code A12} are three different
 *       start numbers and must all survive unchanged. Only surrounding whitespace is removed.</li>
 *   <li>{@code startTime} is a WinLaufen <em>time of day</em>, kept as the delivered text. It
 *       carries no date, no time zone and no UTC instant, and this record must not turn it into
 *       one. Its syntax is checked, and a fraction of only zeros is dropped (#175).</li>
 * </ul>
 *
 * <p>Optional values are the empty string when the source did not supply them; no field is null.
 *
 * <p>{@code computed} names the fields the bridge calculated from a WinLaufen competition file
 * (#158) instead of taking them from an export: {@code className}, {@code startTime},
 * {@code course}, {@code heatStartTimes}. It is empty for imported values.
 *
 * <p>{@code heatStartTimes} are the start times of a technique sprint per heat (#189): index =
 * heat − 1, as WinLaufen's {@code roundOrHeat}, in the full length the source delivered, with
 * {@code ""} for an empty value and the same rules as {@code startTime}. Unused heats carry
 * WinLaufen's default times and are kept. Without heat start times in the source the list is
 * empty; {@code startTime} is then the only start time, and otherwise the one of heat 1.
 */
public record StartListEntry(String bib, String className, String startTime, String lastName,
                             String firstName, String club, String association, String course,
                             String birthYear, String gender, String nation, String teamName,
                             List<StartListMember> members, List<String> computed,
                             List<String> heatStartTimes) {

    /** The fields that can be calculated from a competition file. */
    public static final List<String> COMPUTABLE_FIELDS =
            List.of("className", "startTime", "course", "heatStartTimes");

    /** Longest accepted value of a single field. A defensive bound, not a competition rule. */
    public static final int MAX_VALUE_CHARS = 1_024;

    /**
     * {@code H:MM:SS} and {@code HH:MM:SS}, optionally with a fraction after a point or a comma.
     * The seconds are required (#174): after midnight the WinLaufen export shortens 00:01:00 to
     * {@code 1:00} and 00:10:30 to {@code 10:30}, which cannot be told from a time of day.
     */
    private static final Pattern START_TIME =
            Pattern.compile("(\\d{1,2}):([0-5]\\d):([0-5]\\d)(?:[.,](\\d{1,6}))?");

    /** {@code SS}, {@code M:SS} and {@code MM:SS}: a start time after midnight in the export. */
    private static final Pattern SHORTENED = Pattern.compile("\\d{1,2}(?::[0-5]\\d)?");

    /**
     * A fraction of only zeros. WinLaufen writes a recorded start time as {@code 12:00:45.0}
     * (#175); a real tenth stays.
     */
    private static final Pattern ZERO_FRACTION = Pattern.compile("[.,]0+$");

    /**
     * What the WinLaufen export writes as the start time of a start number that has only a status
     * in the start protocol (#175). The start list has no status field: the start time is unknown.
     */
    private static final Set<String> STATUS_ONLY = Set.of("n", "a", "d");

    public StartListEntry {
        bib = required(bib, "StNr");
        className = required(className, "Klasse");
        startTime = startTime(optional(startTime, "Startzeit"));
        lastName = optional(lastName, "Name");
        firstName = optional(firstName, "Vorname");
        club = optional(club, "Verein");
        association = optional(association, "Verband");
        course = optional(course, "Strecke");
        birthYear = optional(birthYear, "Jahrgang");
        gender = optional(gender, "Geschlecht");
        nation = optional(nation, "Nation");
        teamName = optional(teamName, "Name");
        members = members(members);
        computed = computed == null ? List.of() : List.copyOf(computed);
        if (!COMPUTABLE_FIELDS.containsAll(computed)) {
            throw new IllegalArgumentException("Unbekanntes berechnetes Feld: " + computed);
        }
        heatStartTimes = heatStartTimes(heatStartTimes);
    }

    /** An entry without heat start times. */
    public StartListEntry(String bib, String className, String startTime, String lastName,
                          String firstName, String club, String association, String course,
                          String birthYear, String gender, String nation, String teamName,
                          List<StartListMember> members, List<String> computed) {
        this(bib, className, startTime, lastName, firstName, club, association, course, birthYear,
                gender, nation, teamName, members, computed, List.of());
    }

    /** An entry with imported values only. */
    public StartListEntry(String bib, String className, String startTime, String lastName,
                          String firstName, String club, String association, String course,
                          String birthYear, String gender, String nation, String teamName,
                          List<StartListMember> members) {
        this(bib, className, startTime, lastName, firstName, club, association, course, birthYear,
                gender, nation, teamName, members, List.of());
    }

    /** An individual entry: no team name, no members. */
    public StartListEntry(String bib, String className, String startTime, String lastName,
                          String firstName, String club, String association, String course,
                          String birthYear, String gender, String nation) {
        this(bib, className, startTime, lastName, firstName, club, association, course, birthYear,
                gender, nation, "", List.of());
    }

    /**
     * Whether a value is a syntactically valid WinLaufen time of day. The hour is bounded at 23
     * so that a mistyped value cannot silently become a second day.
     */
    public static boolean isValidStartTime(String value) {
        if (value == null || !START_TIME.matcher(value).matches()) {
            return false;
        }
        return Integer.parseInt(value.substring(0, value.indexOf(':'))) <= 23;
    }

    /**
     * A checked start time without a fraction of only zeros; empty for a status letter. A
     * shortened WinLaufen time after midnight is refused with a hint to the competition file,
     * which carries the full time.
     */
    private static String startTime(String value) {
        if (value.isEmpty() || STATUS_ONLY.contains(value)) {
            return "";
        }
        if (!isValidStartTime(value)) {
            if (SHORTENED.matcher(value).matches()) {
                throw new StartListFormatException("Startzeit ohne Stunden oder Sekunden: "
                        + value + ". Erwartet wird HH:MM:SS. Nach Mitternacht kürzt WinLaufen"
                        + " die Startzeiten im Export; importieren Sie dann die Wettkampfdatei"
                        + " (.wtk)");
            }
            throw new StartListFormatException("Ungültige Startzeit: " + value);
        }
        return ZERO_FRACTION.matcher(value).replaceFirst("");
    }

    /** Heat start times, each checked like {@code startTime}; at most {@link ContractLimits#MAX_HEATS}. */
    private static List<String> heatStartTimes(List<String> times) {
        if (times == null || times.isEmpty()) {
            return List.of();
        }
        if (times.size() > ContractLimits.MAX_HEATS) {
            throw new StartListFormatException("Mehr als " + ContractLimits.MAX_HEATS
                    + " Heat-Startzeiten");
        }
        List<String> checked = new ArrayList<>(times.size());
        for (int index = 0; index < times.size(); index++) {
            checked.add(startTime(optional(times.get(index), "Startzeit Heat " + (index + 1))));
        }
        return List.copyOf(checked);
    }

    /** True when this entry carries a start time. */
    public boolean hasStartTime() {
        return !startTime.isEmpty();
    }

    /**
     * Members in ascending position from 1, each value bounded like every other field. The
     * position is the column group number and is kept as delivered, gaps included.
     */
    private static List<StartListMember> members(List<StartListMember> members) {
        if (members == null || members.isEmpty()) {
            return List.of();
        }
        if (members.size() > ContractLimits.MAX_TEAM_MEMBERS) {
            throw new StartListFormatException("Mehr als " + ContractLimits.MAX_TEAM_MEMBERS
                    + " Mitglieder in einer Mannschaft");
        }
        List<StartListMember> checked = new ArrayList<>(members.size());
        int previous = 0;
        for (StartListMember member : members) {
            int position = member.position();
            if (position <= previous || position > ContractLimits.MAX_TEAM_MEMBERS) {
                throw new StartListFormatException("Ungültige Position eines Mitglieds: " + position);
            }
            previous = position;
            checked.add(new StartListMember(position,
                    optional(member.firstName(), "Vorname " + position),
                    optional(member.lastName(), "Name " + position),
                    optional(member.club(), "Verein " + position)));
        }
        return List.copyOf(checked);
    }

    private static String required(String value, String column) {
        String text = optional(value, column);
        if (text.isEmpty()) {
            throw new StartListFormatException(column + " fehlt");
        }
        return text;
    }

    private static String optional(String value, String column) {
        String text = value == null ? "" : value.strip();
        if (text.length() > MAX_VALUE_CHARS) {
            throw new StartListFormatException(column + " überschreitet " + MAX_VALUE_CHARS
                    + " Zeichen");
        }
        return text;
    }
}
