package de.winlaufen.web.bridge.startlist;

import de.winlaufen.web.contract.StartListMember;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Combines the last WinLaufen export and the last competition file into one start list (#158).
 *
 * <p>The rules, as agreed in #158:
 *
 * <ul>
 *   <li>Entries are matched by start number while it is unique in both files, otherwise by
 *       {@code (className, bib)}.</li>
 *   <li>A value only one file supplies is taken from it. An empty value never overrides a value
 *       of the other file: an export taken before WinLaufen showed the start list has empty
 *       pursuit start times although the competition file determines them.</li>
 *   <li>Two different non-empty values: the newer import applies. The difference is reported to
 *       the operator in Bridge Control and not published.</li>
 *   <li>An entry found in only one file is taken over and reported as well.</li>
 * </ul>
 *
 * <p>Whether the result still has unique {@code (className, bib)} pairs is checked by
 * {@link CanonicalStartList} afterwards; a violation rejects the import.
 */
final class StartListMerge {

    record Result(List<StartListEntry> entries, List<StartListDeviation> deviations) {
    }

    private record Field(String name, Function<StartListEntry, String> value) {
    }

    private static final List<Field> FIELDS = List.of(
            new Field("className", StartListEntry::className),
            new Field("startTime", StartListEntry::startTime),
            new Field("course", StartListEntry::course),
            new Field("lastName", StartListEntry::lastName),
            new Field("firstName", StartListEntry::firstName),
            new Field("club", StartListEntry::club),
            new Field("association", StartListEntry::association),
            new Field("birthYear", StartListEntry::birthYear),
            new Field("gender", StartListEntry::gender),
            new Field("nation", StartListEntry::nation),
            new Field("teamName", StartListEntry::teamName));

    /** Upper bound of reported deviations; the rest is summarised by the count. */
    static final int MAX_DEVIATIONS = 500;

    private StartListMerge() {
    }

    /**
     * @param export the last export, or {@code null}
     * @param wtk    the last competition file, or {@code null}
     */
    static Result merge(StartListFile export, StartListFile wtk) {
        if (export == null || wtk == null) {
            StartListFile only = export == null ? wtk : export;
            return new Result(only == null ? List.of() : only.entries(), List.of());
        }
        boolean wtkNewer = !wtk.importedAt().isBefore(export.importedAt());
        StartListFile newer = wtkNewer ? wtk : export;
        StartListFile older = wtkNewer ? export : wtk;
        boolean byBib = uniqueBibs(export.entries()) && uniqueBibs(wtk.entries());
        Map<Object, StartListEntry> olderByKey = new LinkedHashMap<>();
        for (StartListEntry entry : older.entries()) {
            olderByKey.put(key(entry, byBib), entry);
        }
        List<StartListEntry> entries = new ArrayList<>();
        List<StartListDeviation> deviations = new ArrayList<>();
        for (StartListEntry entry : newer.entries()) {
            StartListEntry other = olderByKey.remove(key(entry, byBib));
            if (other == null) {
                entries.add(entry);
                report(deviations, entry.bib(), "entry", wtkNewer ? "" : "vorhanden",
                        wtkNewer ? "vorhanden" : "");
                continue;
            }
            StartListEntry fromExport = wtkNewer ? other : entry;
            StartListEntry fromWtk = wtkNewer ? entry : other;
            entries.add(combine(fromExport, fromWtk, wtkNewer, deviations));
        }
        for (StartListEntry entry : olderByKey.values()) {
            entries.add(entry);
            report(deviations, entry.bib(), "entry", wtkNewer ? "vorhanden" : "",
                    wtkNewer ? "" : "vorhanden");
        }
        return new Result(entries, deviations);
    }

    private static StartListEntry combine(StartListEntry export, StartListEntry wtk,
                                          boolean wtkNewer, List<StartListDeviation> deviations) {
        Map<String, String> values = new HashMap<>();
        Set<String> computed = new HashSet<>();
        for (Field field : FIELDS) {
            String fromExport = field.value().apply(export);
            String fromWtk = field.value().apply(wtk);
            boolean takeWtk;
            if (fromExport.isEmpty() || fromWtk.isEmpty()) {
                takeWtk = fromExport.isEmpty() && !fromWtk.isEmpty();
            } else if (fromExport.equals(fromWtk)) {
                takeWtk = false;
            } else {
                takeWtk = wtkNewer;
                report(deviations, export.bib(), field.name(), fromExport, fromWtk);
            }
            values.put(field.name(), takeWtk ? fromWtk : fromExport);
            if (takeWtk && wtk.computed().contains(field.name())) {
                computed.add(field.name());
            }
        }
        List<StartListMember> members;
        if (export.members().isEmpty() || wtk.members().isEmpty()
                || export.members().equals(wtk.members())) {
            members = export.members().isEmpty() ? wtk.members() : export.members();
        } else {
            members = wtkNewer ? wtk.members() : export.members();
            report(deviations, export.bib(), "members", describe(export.members()),
                    describe(wtk.members()));
        }
        List<String> marks = StartListEntry.COMPUTABLE_FIELDS.stream()
                .filter(computed::contains).toList();
        String bib = wtkNewer ? wtk.bib() : export.bib();
        return new StartListEntry(bib, values.get("className"), values.get("startTime"),
                values.get("lastName"), values.get("firstName"), values.get("club"),
                values.get("association"), values.get("course"), values.get("birthYear"),
                values.get("gender"), values.get("nation"), values.get("teamName"), members, marks);
    }

    private static String describe(List<StartListMember> members) {
        return String.join(", ", members.stream()
                .map(member -> member.position() + " " + member.firstName() + " "
                        + member.lastName()).toList());
    }

    private static void report(List<StartListDeviation> deviations, String bib, String field,
                               String exportValue, String wtkValue) {
        if (deviations.size() < MAX_DEVIATIONS) {
            deviations.add(new StartListDeviation(bib, field, exportValue, wtkValue));
        }
    }

    private static boolean uniqueBibs(List<StartListEntry> entries) {
        Set<String> seen = new HashSet<>();
        for (StartListEntry entry : entries) {
            if (!seen.add(entry.bib())) {
                return false;
            }
        }
        return true;
    }

    private static Object key(StartListEntry entry, boolean byBib) {
        return byBib ? entry.bib() : List.of(entry.className(), entry.bib());
    }
}
