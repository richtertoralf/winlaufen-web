package de.winlaufen.web.bridge.startlist;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * The changes of a new start list against the previous one (#158), for the operator only.
 *
 * <p>An import always replaces the whole start list. This comparison does not change that; it
 * only tells the operator what the replacement did, so a mistake shows before the audience sees
 * it: a participant that disappeared, a class that changed, or start times that became empty
 * because a pursuit was exported before WinLaufen showed the start list.
 */
public final class StartListChanges {

    /** Upper bound of listed changes; the counts cover all of them. */
    static final int MAX_LISTED = 500;

    private record Field(String name, Function<StartListEntry, String> value) {
    }

    private static final List<Field> FIELDS = List.of(
            new Field("startTime", StartListEntry::startTime),
            new Field("course", StartListEntry::course),
            new Field("lastName", StartListEntry::lastName),
            new Field("firstName", StartListEntry::firstName),
            new Field("club", StartListEntry::club),
            new Field("association", StartListEntry::association),
            new Field("birthYear", StartListEntry::birthYear),
            new Field("gender", StartListEntry::gender),
            new Field("nation", StartListEntry::nation),
            new Field("teamName", StartListEntry::teamName),
            new Field("heatStartTimes", entry -> String.join(", ", entry.heatStartTimes())));

    /**
     * @param changes          the listed changes, at most {@link #MAX_LISTED}
     * @param count            all changes
     * @param emptiedStartTimes entries whose start time was set before and is empty now
     */
    public record Result(List<StartListChange> changes, int count, int emptiedStartTimes) {

        public static final Result NONE = new Result(List.of(), 0, 0);

        public Result {
            changes = List.copyOf(changes);
        }
    }

    private StartListChanges() {
    }

    static Result between(List<StartListEntry> before, List<StartListEntry> after) {
        Map<List<String>, StartListEntry> previous = new LinkedHashMap<>();
        for (StartListEntry entry : before) {
            previous.put(key(entry), entry);
        }
        List<StartListChange> changes = new ArrayList<>();
        int count = 0;
        int emptied = 0;
        for (StartListEntry entry : after) {
            StartListEntry old = previous.remove(key(entry));
            if (old == null) {
                count = add(changes, count, new StartListChange(entry.bib(), entry.className(),
                        "added", "", describe(entry)));
                continue;
            }
            for (Field field : FIELDS) {
                String was = field.value().apply(old);
                String is = field.value().apply(entry);
                if (!withoutLeadingZero(was).equals(withoutLeadingZero(is))) {
                    count = add(changes, count, new StartListChange(entry.bib(),
                            entry.className(), field.name(), was, is));
                    if (field.name().equals("startTime") && is.isEmpty()) {
                        emptied++;
                    }
                }
            }
            if (!old.members().equals(entry.members())) {
                count = add(changes, count, new StartListChange(entry.bib(), entry.className(),
                        "members", members(old), members(entry)));
            }
        }
        for (StartListEntry entry : previous.values()) {
            count = add(changes, count, new StartListChange(entry.bib(), entry.className(),
                    "removed", describe(entry), ""));
        }
        return new Result(changes, count, emptied);
    }

    /**
     * The export of WinLaufen writes a start time before ten o'clock as {@code 9:00:00}, the
     * start time computed from the competition file is {@code 09:00:00} (#204). Both are the same
     * time and no change; the values themselves stay as delivered.
     */
    private static String withoutLeadingZero(String value) {
        return LEADING_ZERO.matcher(value).replaceAll("$1$2");
    }

    private static final Pattern LEADING_ZERO = Pattern.compile("(^|, )0(\\d:\\d\\d:\\d\\d)");

    private static int add(List<StartListChange> changes, int count, StartListChange change) {
        if (changes.size() < MAX_LISTED) {
            changes.add(change);
        }
        return count + 1;
    }

    private static List<String> key(StartListEntry entry) {
        return List.of(entry.className(), entry.bib());
    }

    private static String describe(StartListEntry entry) {
        String name = entry.teamName().isEmpty()
                ? (entry.lastName() + " " + entry.firstName()).strip() : entry.teamName();
        return name.isEmpty() ? entry.bib() : name;
    }

    private static String members(StartListEntry entry) {
        return String.join(", ", entry.members().stream()
                .map(member -> member.position() + " " + member.firstName() + " "
                        + member.lastName()).toList());
    }
}
