package de.winlaufen.web.contract;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One start-list participant on the wire, carrying the values the source supplied.
 *
 * <p>The fields map to the known WinLaufen export columns: {@code bib} is {@code StNr},
 * {@code className} is {@code Klasse}, {@code startTime} is {@code Startzeit}, {@code lastName}
 * is {@code Name}, {@code firstName} is {@code Vorname}, {@code club} is {@code Verein},
 * {@code association} is {@code Verband}, {@code course} is {@code Strecke}, {@code birthYear}
 * is {@code Jahrgang}, {@code gender} is {@code Geschlecht} and {@code nation} is {@code Nation}.
 *
 * <p>A relay export is one entry per team (#74): {@code teamName} is its {@code Name} column and
 * {@code members} its numbered groups; {@code lastName} and {@code firstName} then stay empty, so
 * the surname field never carries a team name. For an individual entry {@code teamName} is empty
 * and {@code members} is an empty list. {@code null} in either means the sender did not supply the
 * field — a bridge older than it — and never "no team".
 *
 * <p>Every value stays text, exactly as the bridge holds it. In particular {@code bib} is never a
 * number — {@code 0012}, {@code 12} and {@code A12} are three different start numbers — and
 * {@code startTime} stays a WinLaufen time of day without date or time zone. There is no
 * participant identifier: the source supplies none, so the contract carries none.
 *
 * <p>{@code computed} names the fields the bridge calculated from a WinLaufen competition file
 * instead of taking them from an export (#158): {@code className}, {@code startTime},
 * {@code course}, {@code heatStartTimes}. A bridge leaves it out ({@code null}) when nothing was
 * computed, so an entry from an export alone looks exactly as before #158.
 *
 * <p>{@code heatStartTimes} are the start times of a technique sprint per heat (#189), index =
 * {@code roundOrHeat}, in the full length the source delivered and with {@code ""} for an empty
 * value. {@code startTime} stays the time of heat 1. A bridge leaves the field out when the source
 * has no heat start times; {@code null} therefore means no heat start times, from an older bridge
 * as from a start list without heats.
 */
public record StartListRow(String bib, String className, String startTime, String lastName,
                           String firstName, String club, String association, String course,
                           String birthYear, String gender, String nation, String teamName,
                           List<StartListMember> members,
                           @JsonInclude(JsonInclude.Include.NON_NULL) List<String> computed,
                           @JsonInclude(JsonInclude.Include.NON_NULL) List<String> heatStartTimes) {

    /** The field names {@code computed} may contain. */
    public static final List<String> COMPUTABLE_FIELDS =
            List.of("className", "startTime", "course", "heatStartTimes");

    public StartListRow {
        members = members == null ? null : List.copyOf(members);
        computed = computed == null ? null : List.copyOf(computed);
        // An empty list and no list mean the same: no heat start times. A null value inside stays
        // for the validation to reject instead of failing here.
        heatStartTimes = heatStartTimes == null || heatStartTimes.isEmpty() ? null
                : Collections.unmodifiableList(new ArrayList<>(heatStartTimes));
    }

    /** An entry without heat start times, as a bridge before #189 sends it. */
    public StartListRow(String bib, String className, String startTime, String lastName,
                        String firstName, String club, String association, String course,
                        String birthYear, String gender, String nation, String teamName,
                        List<StartListMember> members, List<String> computed) {
        this(bib, className, startTime, lastName, firstName, club, association, course, birthYear,
                gender, nation, teamName, members, computed, null);
    }

    /** An entry without {@code computed}, as a bridge before #158 sends it. */
    public StartListRow(String bib, String className, String startTime, String lastName,
                        String firstName, String club, String association, String course,
                        String birthYear, String gender, String nation, String teamName,
                        List<StartListMember> members) {
        this(bib, className, startTime, lastName, firstName, club, association, course, birthYear,
                gender, nation, teamName, members, null, null);
    }

    /** An entry without the team fields, as an older bridge sends it. */
    public StartListRow(String bib, String className, String startTime, String lastName,
                        String firstName, String club, String association, String course,
                        String birthYear, String gender, String nation) {
        this(bib, className, startTime, lastName, firstName, club, association, course, birthYear,
                gender, nation, null, null, null, null);
    }
}
