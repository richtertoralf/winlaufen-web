package de.winlaufen.web.bridge.startlist.wtk;

import de.winlaufen.web.bridge.startlist.StartListFormatException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Positional access to the top-level objects of a competition file.
 *
 * <p>The positions are the ones documented in {@code docs/WINLAUFEN_PROTOCOL.md} (competition
 * file). They were determined by changing one value at a time in WinLaufen 21 and comparing the
 * saved files; WinLaufen 20 files have the same layout. A missing position reads as empty, a
 * value of an unexpected type as a format error.
 */
final class WtkFile {

    private static final int HEADER = 0;
    private static final int COMPETITION_TYPE = 3;
    private static final int LIST_HEADS = 4;
    private static final int START_PROTOCOL = 5;
    private static final int FINISH_PROTOCOL = 6;
    private static final int ALL_CLASSES = 10;
    private static final int CLASSES = 11;
    private static final int CATEGORIES = 12;
    private static final int TEAMS = 13;
    private static final int DRAW_MODE = 14;
    private static final int PARTICIPANTS = 24;
    private static final int SHOOTING = 25;
    private static final int FIRST_ASSIGNMENT = 26;

    private final List<Object> objects;

    WtkFile(List<Object> objects) {
        this.objects = objects;
        if (objects.size() <= FIRST_ASSIGNMENT || !(objects.get(HEADER) instanceof List<?>)) {
            throw new StartListFormatException("Unbekannter Aufbau der Wettkampfdatei");
        }
        int current = currentCompetition();
        if (current < 0 || current > lastCompetition()
                || FIRST_ASSIGNMENT + current >= objects.size()) {
            throw new StartListFormatException("Aktueller Wettkampf fehlt in der Wettkampfdatei");
        }
    }

    List<Object> header() {
        return list(objects.get(HEADER));
    }

    /**
     * The competition open in WinLaufen when the file was saved, from 0 (#173). In a series it
     * need not be the last one.
     */
    int currentCompetition() {
        return intAt(header(), 2);
    }

    /** The last competition of the series, from 0: the number of competitions − 1. */
    int lastCompetition() {
        return intAt(header(), 1);
    }

    /** The season WinLaufen uses for age classes. */
    int season() {
        return intAt(header(), 4);
    }

    /** The competition the pursuit of {@code competition} takes its gaps from, from 0. */
    int baseCompetition(int competition) {
        return intAt(list(at(header(), 10)), competition);
    }

    /** Timing precision of a competition, an index into WinLaufen's list of six levels. */
    int precision(int competition) {
        return intAt(list(at(header(), 20)), competition);
    }

    /** The competition type of a competition, for example {@code Techniksprint} (#189). */
    String competitionType(int competition) {
        return text(list(object(COMPETITION_TYPE)), competition);
    }

    String drawMode(int competition) {
        return text(list(object(DRAW_MODE)), competition);
    }

    List<Object> allClassesRow(int competition) {
        return list(at(list(at(list(object(ALL_CLASSES)), competition)), 0));
    }

    List<Object> classes(int competition) {
        return list(at(list(object(CLASSES)), competition));
    }

    List<Object> categories(int competition) {
        return list(at(list(object(CATEGORIES)), competition));
    }

    List<Object> teams() {
        return list(object(TEAMS));
    }

    List<Object> listHeads(int competition) {
        return list(at(list(object(LIST_HEADS)), competition));
    }

    /** {@code [bibs, times, …]} of the start protocol of a competition. */
    List<Object> startProtocol(int competition) {
        return list(at(list(at(list(object(START_PROTOCOL)), competition)), 0));
    }

    /** {@code [bibs, times, …]} of the finish protocol of a competition. */
    List<Object> finishProtocol(int competition) {
        return list(at(list(at(list(object(FINISH_PROTOCOL)), competition)), 0));
    }

    /** Participants by id, in file order. */
    Map<Object, List<Object>> participantsById() {
        Map<Object, List<Object>> people = new LinkedHashMap<>();
        for (Object item : list(object(PARTICIPANTS))) {
            List<Object> person = list(item);
            Integer id = integer(at(person, 7));
            if (id != null && id > 0) {
                people.put(id, person);
            }
        }
        return people;
    }

    /** Participant id → {@code [team, bib, …]} in a competition. */
    Map<Object, List<Object>> assignment(int competition) {
        Map<Object, List<Object>> result = new LinkedHashMap<>();
        Object table = at(list(object(FIRST_ASSIGNMENT + competition)), 0);
        if (table instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                Integer id = integer(entry.getKey());
                if (id != null) {
                    result.put(id, list(entry.getValue()));
                }
            }
        }
        return result;
    }

    /** The misses per shooting of a participant in a competition; empty if none recorded. */
    List<Object> shooting(int competition, Object personId) {
        Object table = at(list(object(SHOOTING)), competition);
        if (!(table instanceof Map<?, ?> map)) {
            return List.of();
        }
        Object values = map.get(personId);
        if (values == null) {
            return List.of();
        }
        return list(at(list(at(list(values), 12)), 0));
    }

    private Object object(int index) {
        return index < objects.size() ? objects.get(index) : null;
    }

    // --- Value helpers -------------------------------------------------------------------------

    /** The element at {@code index}, or {@code null} beyond the end. */
    static Object at(List<Object> values, int index) {
        return values != null && index >= 0 && index < values.size() ? values.get(index) : null;
    }

    /** A list value; {@code null} reads as empty, any other type is a format error. */
    @SuppressWarnings("unchecked")
    static List<Object> list(Object value) {
        if (value == null) {
            return List.of();
        }
        if (value instanceof List<?> list) {
            return (List<Object>) list;
        }
        if (value instanceof Object[] array) {
            return Arrays.asList(array);
        }
        if (value instanceof int[] array) {
            return Arrays.stream(array).<Object>mapToObj(Integer::valueOf).toList();
        }
        if (value instanceof double[] array) {
            return Arrays.stream(array).<Object>mapToObj(Double::valueOf).toList();
        }
        if (value instanceof boolean[] array) {
            List<Object> values = new ArrayList<>(array.length);
            for (boolean item : array) {
                values.add(item);
            }
            return values;
        }
        throw new StartListFormatException("Unerwarteter Wert in der Wettkampfdatei");
    }

    static Integer integer(Object value) {
        if (value instanceof Integer number) {
            return number;
        }
        if (value instanceof String text) {
            try {
                return Integer.parseInt(text.strip());
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return null;
    }

    static int intAt(List<Object> values, int index) {
        Integer value = integer(at(values, index));
        return value == null ? 0 : value;
    }

    /** Largest decimal scale (either sign) that is turned into text. */
    static final int MAX_DECIMAL_SCALE = 64;

    /** A value as text: strings unchanged, numbers in their plain form, nothing as {@code ""}. */
    static String text(List<Object> values, int index) {
        return text(at(values, index));
    }

    static String text(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof BigDecimal decimal) {
            // The plain form of an extreme scale would be gigantic; real files never carry one.
            if (Math.abs((long) decimal.scale()) > MAX_DECIMAL_SCALE) {
                throw new StartListFormatException("Unerwarteter Wert in der Wettkampfdatei");
            }
            return decimal.toPlainString();
        }
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        return "";
    }
}
