package de.winlaufen.web.bridge.startlist;

import de.winlaufen.web.contract.ContractLimits;
import de.winlaufen.web.contract.StartListMember;
import de.winlaufen.web.bridge.startlist.wtk.WtkStartList;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a WinLaufen start-list export into a validated {@link StartListImport}.
 *
 * <p>The parser is an input adapter, nothing more. It never touches the stored start list: either
 * it returns a complete, fully validated import, or it throws and the bridge keeps exactly the
 * start list it had. There is no partial adoption.
 *
 * <p>It also stays strictly out of competition semantics. It does not ask whether this is the same
 * competition as before, whether a participant is the same person, whether a class was merely
 * corrected or whether a new bib means a new entry. None of that is decidable from an export, and
 * none of it is this component's job.
 *
 * <p>Supported input, matching the observed real exports: CSV with a comma or a semicolon, UTF-8
 * with or without BOM, Windows-1252, CRLF or LF line endings, and OOXML {@code .xlsx}. The old
 * binary {@code .xls} is rejected with a clear message instead of being misread.
 *
 * <p>A relay export (#74) carries numbered column groups {@code Vorname n}, {@code Name n},
 * {@code Verein n}, {@code Laufzeit n} and {@code Schießen n}, one row per team. Its {@code Name}
 * column is the team name and becomes {@code teamName}, the groups become {@code members}.
 * {@code Laufzeit n} and {@code Schießen n} are empty in a start-list export and are not taken
 * over.
 *
 * <p>A technique sprint export (#189) has the columns {@code Startzeit Heat 1} to
 * {@code Startzeit Heat 4} instead of {@code Startzeit}. They become {@code heatStartTimes}, and
 * {@code Startzeit Heat 1} is also {@code startTime}.
 */
public final class StartListParser {

    /** The known WinLaufen export columns. An unknown column is a rejected file, not a guess. */
    static final List<String> KNOWN_COLUMNS = List.of(
            "Name", "Vorname", "Verein", "Verband", "StNr", "Klasse", "Strecke",
            "Startzeit", "Jahrgang", "Geschlecht", "Nation");

    /**
     * Without these two columns an entry cannot be addressed at all. {@code Startzeit} is
     * deliberately not required: a start list without start times is still a useful participant
     * list, it merely carries no start time.
     */
    static final List<String> REQUIRED_COLUMNS = List.of("StNr", "Klasse");

    /** A numbered column group of a relay export, for example {@code Vorname 2}. */
    private static final Pattern MEMBER_COLUMN =
            Pattern.compile("(Vorname|Name|Verein|Laufzeit|Schießen) ([1-9][0-9]?)");

    /**
     * A start time per heat of a technique sprint (#189), for example {@code Startzeit Heat 2}.
     * WinLaufen 21.0 writes these columns instead of {@code Startzeit}, always all four.
     */
    private static final Pattern HEAT_COLUMN = Pattern.compile("Startzeit Heat ([1-9])");

    /** Defensive bound on the accepted upload size. The largest observed real export is ~260 KB. */
    public static final int MAX_INPUT_BYTES = 16 * 1024 * 1024;

    private static final char[] DELIMITERS = {',', ';'};
    private static final char BOM = '\uFEFF';
    private static final byte[] UTF8_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    private StartListParser() { }

    /**
     * @param data     the raw file content
     * @param fileName the original file name; its extension selects the format
     * @throws StartListFormatException if the input is not a usable start list
     */
    public static StartListImport parse(byte[] data, String fileName) {
        if (data == null || data.length == 0) {
            throw new StartListFormatException("Startlistendatei ist leer");
        }
        if (data.length > MAX_INPUT_BYTES) {
            throw new StartListFormatException("Startlistendatei ist größer als "
                    + MAX_INPUT_BYTES + " Bytes");
        }
        String label = label(fileName);
        return switch (extension(label)) {
            case "csv", "txt" -> {
                Decoded text = decode(data);
                List<List<String>> rows = csvRows(text.text());
                yield new StartListImport(StartListSource.IMPORT_CSV, label, entries(rows),
                        text.encoding(), null, List.of(), recordedHeats(rows));
            }
            case "xlsx" -> {
                List<List<String>> rows = XlsxSheetReader.readFirstSheet(data);
                yield new StartListImport(StartListSource.IMPORT_XLSX, label, entries(rows),
                        "XLSX", null, List.of(), recordedHeats(rows));
            }
            case "wtk" -> WtkStartList.parse(data, label);
            case "xls" -> throw new StartListFormatException(
                    "Das alte Format .xls wird nicht unterstützt; bitte als CSV oder XLSX "
                            + "exportieren");
            default -> throw new StartListFormatException(
                    "Nicht unterstütztes Startlistenformat: " + label);
        };
    }

    // --- Encoding ------------------------------------------------------------------------------

    /**
     * A UTF-8 BOM is removed, then UTF-8 is tried strictly; only a byte sequence that is not valid
     * UTF-8 is read as Windows-1252. That order matters because the observed real CSV exports are
     * Windows-1252 while hand-made files are usually UTF-8, and a wrong guess would corrupt umlauts
     * in club and class names.
     *
     * <p>Windows-1252 is read strictly (#38, rule shared with gfx-engine): five byte values are
     * not assigned in it, and a file containing one is in another encoding, typically Windows-1250
     * with Czech or Polish names. Such a file is refused with byte, line and remedy instead of
     * taking over a replacement character. No further encodings are guessed.
     */
    record Decoded(String text, String encoding) { }

    private static Decoded decode(byte[] data) {
        byte[] content = data;
        if (content.length >= UTF8_BOM.length
                && content[0] == UTF8_BOM[0] && content[1] == UTF8_BOM[1]
                && content[2] == UTF8_BOM[2]) {
            content = Arrays.copyOfRange(content, UTF8_BOM.length, content.length);
        }
        try {
            return new Decoded(StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(content))
                    .toString(), "UTF-8");
        } catch (CharacterCodingException notUtf8) {
            int line = 1;
            for (byte value : content) {
                int unsigned = value & 0xFF;
                if (unsigned == '\n') {
                    line++;
                } else if (unsigned == 0x81 || unsigned == 0x8D || unsigned == 0x8F
                        || unsigned == 0x90 || unsigned == 0x9D) {
                    throw new StartListFormatException(String.format(
                            "Zeichen nicht lesbar: Byte 0x%02X in Zeile %d. Die Datei ist weder UTF-8 "
                                    + "noch Windows-1252, etwa mit tschechischen oder polnischen Namen. "
                                    + "Bitte als XLSX exportieren oder als UTF-8 speichern.", unsigned, line));
                }
            }
            return new Decoded(new String(content, Charset.forName("windows-1252")), "Windows-1252");
        }
    }

    // --- CSV -----------------------------------------------------------------------------------

    /**
     * Picks the delimiter by how many known column names the first row yields. Sniffing characters
     * alone would misread a semicolon file whose club names contain commas, and the header of a
     * WinLaufen export is a reliable fingerprint.
     */
    private static List<List<String>> csvRows(String text) {
        List<List<String>> best = null;
        int bestScore = -1;
        boolean ambiguous = false;
        for (char delimiter : DELIMITERS) {
            List<List<String>> rows = tokenize(text, delimiter);
            int score = rows.isEmpty() ? 0 : knownColumns(rows.getFirst());
            if (score > bestScore) {
                bestScore = score;
                best = rows;
                ambiguous = false;
            } else if (score == bestScore) {
                ambiguous = true;
            }
        }
        if (bestScore < 2 || ambiguous) {
            throw new StartListFormatException(
                    "Trennzeichen der CSV-Datei ist aus der Kopfzeile nicht bestimmbar");
        }
        return best;
    }

    private static int knownColumns(List<String> header) {
        Set<String> found = new HashSet<>();
        for (String cell : header) {
            String name = normalize(cell);
            if (KNOWN_COLUMNS.contains(name) || heatNumber(name) > 0) {
                found.add(name);
            }
        }
        return found.size();
    }

    /**
     * Splits the text into rows of fields following RFC 4180: a field may be quoted, a doubled
     * quote inside a quoted field is a literal quote, and a quoted field may contain the delimiter
     * and line breaks. CRLF, LF and a lone CR all end a row.
     */
    private static List<List<String>> tokenize(String text, char delimiter) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;

        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (quoted) {
                if (character != '"') {
                    field.append(character);
                } else if (index + 1 < text.length() && text.charAt(index + 1) == '"') {
                    field.append('"');
                    index++;
                } else {
                    quoted = false;
                }
            } else if (character == '"' && field.isEmpty()) {
                quoted = true;
            } else if (character == delimiter) {
                row.add(field.toString());
                field.setLength(0);
            } else if (character == '\n' || character == '\r') {
                if (character == '\r' && index + 1 < text.length() && text.charAt(index + 1) == '\n') {
                    index++;
                }
                row.add(field.toString());
                field.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
            } else {
                field.append(character);
            }
        }
        if (!field.isEmpty() || !row.isEmpty()) {
            row.add(field.toString());
            rows.add(row);
        }
        return rows;
    }

    // --- Rows to entries -----------------------------------------------------------------------

    private static List<StartListEntry> entries(List<List<String>> rows) {
        if (rows.isEmpty()) {
            throw new StartListFormatException("Startlistendatei ist leer");
        }
        Map<String, Integer> columns = header(rows.getFirst());
        Set<Integer> named = new HashSet<>(columns.values());

        List<StartListEntry> entries = new ArrayList<>();
        for (int index = 1; index < rows.size(); index++) {
            List<String> row = rows.get(index);
            int line = index + 1;
            if (row.stream().allMatch(cell -> cell == null || cell.isBlank())) {
                continue;
            }
            for (int column = 0; column < row.size(); column++) {
                if (!named.contains(column) && !row.get(column).isBlank()) {
                    throw new StartListFormatException(
                            "Zeile " + line + " hat einen Wert in einer Spalte ohne Überschrift");
                }
            }
            try {
                entries.add(entry(columns, row));
            } catch (StartListFormatException ex) {
                throw new StartListFormatException("Zeile " + line + ": " + ex.getMessage(), ex);
            }
        }
        if (entries.isEmpty()) {
            throw new StartListFormatException("Startliste enthält keine Teilnehmer");
        }
        return entries;
    }

    /**
     * Validates the header row and maps every named column to its position.
     *
     * <p>Empty header cells are tolerated and their columns must stay empty: the real WinLaufen CSV
     * export ends every line with a trailing separator, so the header carries one empty column.
     */
    private static Map<String, Integer> header(List<String> cells) {
        Map<String, Integer> columns = new LinkedHashMap<>();
        for (int index = 0; index < cells.size(); index++) {
            String name = normalize(cells.get(index));
            if (name.isEmpty()) {
                continue;
            }
            if (!KNOWN_COLUMNS.contains(name) && memberPosition(name) == 0 && heatNumber(name) == 0) {
                // #176: WinLaufen offers several exports; this one is not the start list export.
                throw new StartListFormatException("Unbekannte Spalte: " + name + ". Exportieren"
                        + " Sie die Startliste in WinLaufen mit „aus Startliste/Startboxenliste“"
                        + " oder importieren Sie die Wettkampfdatei (.wtk)");
            }
            if (columns.putIfAbsent(name, index) != null) {
                throw new StartListFormatException("Spalte kommt mehrfach vor: " + name);
            }
        }
        for (String required : REQUIRED_COLUMNS) {
            if (!columns.containsKey(required)) {
                throw new StartListFormatException("Pflichtspalte fehlt: " + required);
            }
        }
        // The observed relay export has no unnumbered "Vorname"; which part of a team name it
        // would be is not known, so such a file is refused instead of guessed.
        if (!memberPositions(columns).isEmpty() && columns.containsKey("Vorname")) {
            throw new StartListFormatException(
                    "Spalte Vorname neben den Staffel-Spalten ist nicht vorgesehen");
        }
        // #189: the heats are numbered from 1 without gaps, and which column would be the start
        // time next to an unnumbered one is not known; anything else is refused, not guessed.
        int heats = heatCount(columns);
        for (int heat = 1; heat <= heats; heat++) {
            if (!columns.containsKey("Startzeit Heat " + heat)) {
                throw new StartListFormatException("Spalte Startzeit Heat " + heat + " fehlt");
            }
        }
        if (heats > 0 && columns.containsKey("Startzeit")) {
            throw new StartListFormatException(
                    "Spalte Startzeit neben den Spalten Startzeit Heat ist nicht vorgesehen");
        }
        return columns;
    }

    /**
     * #199: the heats, from 0, with a recorded start time. WinLaufen writes a time recorded in the
     * start protocol with a fraction ({@code 17:40:33.40}, also {@code 17:40:00.00}) and a planned
     * one without; this is read before the start list drops a fraction of only zeros.
     */
    private static Set<Integer> recordedHeats(List<List<String>> rows) {
        Set<Integer> heats = new TreeSet<>();
        if (rows.isEmpty()) {
            return heats;
        }
        Map<String, Integer> columns = header(rows.getFirst());
        for (int heat = 1; heat <= heatCount(columns); heat++) {
            int index = columns.get("Startzeit Heat " + heat);
            for (List<String> row : rows.subList(1, rows.size())) {
                String value = index < row.size() && row.get(index) != null ? row.get(index).strip() : "";
                if (RECORDED_TIME.matcher(value).matches()) {
                    heats.add(heat - 1);
                    break;
                }
            }
        }
        return heats;
    }

    /** A time of day with a fraction, as WinLaufen exports a recorded start time. */
    private static final Pattern RECORDED_TIME = Pattern.compile("\\d{1,2}:\\d{2}:\\d{2}[.,]\\d+");

    /** The heat of a {@code Startzeit Heat n} column, or 0 for any other column. */
    private static int heatNumber(String name) {
        Matcher matcher = HEAT_COLUMN.matcher(name);
        if (!matcher.matches()) {
            return 0;
        }
        int heat = Integer.parseInt(matcher.group(1));
        return heat <= ContractLimits.MAX_HEATS ? heat : 0;
    }

    /** The highest heat column in the header; 0 for a start list without heats. */
    private static int heatCount(Map<String, Integer> columns) {
        int heats = 0;
        for (String name : columns.keySet()) {
            heats = Math.max(heats, heatNumber(name));
        }
        return heats;
    }

    /** The group number of a relay column, or 0 for any other column. */
    private static int memberPosition(String name) {
        Matcher matcher = MEMBER_COLUMN.matcher(name);
        if (!matcher.matches()) {
            return 0;
        }
        int position = Integer.parseInt(matcher.group(2));
        return position <= ContractLimits.MAX_TEAM_MEMBERS ? position : 0;
    }

    /** The group numbers present in the header, ascending; empty for an individual export. */
    private static Set<Integer> memberPositions(Map<String, Integer> columns) {
        Set<Integer> positions = new TreeSet<>();
        for (String name : columns.keySet()) {
            int position = memberPosition(name);
            if (position > 0) {
                positions.add(position);
            }
        }
        return positions;
    }

    private static StartListEntry entry(Map<String, Integer> columns, List<String> row) {
        Set<Integer> positions = memberPositions(columns);
        boolean team = !positions.isEmpty();
        List<StartListMember> members = new ArrayList<>();
        for (int position : positions) {
            StartListMember member = new StartListMember(position,
                    cell(columns, row, "Vorname " + position),
                    cell(columns, row, "Name " + position),
                    cell(columns, row, "Verein " + position));
            // An empty group is a team with fewer members, not a member without a name.
            if (!(member.firstName().isBlank() && member.lastName().isBlank()
                    && member.club().isBlank())) {
                members.add(member);
            }
        }
        // #189: with heats, startTime is the one of heat 1.
        List<String> heatStartTimes = new ArrayList<>();
        for (int heat = 1; heat <= heatCount(columns); heat++) {
            heatStartTimes.add(cell(columns, row, "Startzeit Heat " + heat));
        }
        return new StartListEntry(
                cell(columns, row, "StNr"),
                cell(columns, row, "Klasse"),
                heatStartTimes.isEmpty() ? cell(columns, row, "Startzeit") : heatStartTimes.getFirst(),
                team ? "" : cell(columns, row, "Name"),
                cell(columns, row, "Vorname"),
                cell(columns, row, "Verein"),
                cell(columns, row, "Verband"),
                cell(columns, row, "Strecke"),
                cell(columns, row, "Jahrgang"),
                cell(columns, row, "Geschlecht"),
                cell(columns, row, "Nation"),
                team ? cell(columns, row, "Name") : "",
                members, List.of(), heatStartTimes);
    }

    /** A row may be shorter than the header; the missing trailing columns are simply empty. */
    private static String cell(Map<String, Integer> columns, List<String> row, String name) {
        Integer index = columns.get(name);
        return index == null || index >= row.size() ? "" : row.get(index);
    }

    // --- File name -----------------------------------------------------------------------------

    private static String label(String fileName) {
        String name = fileName == null ? "" : fileName.strip();
        if (name.isEmpty()) {
            throw new StartListFormatException("Dateiname fehlt");
        }
        int separator = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        name = name.substring(separator + 1);
        if (name.isEmpty() || name.length() > CanonicalStartList.MAX_SOURCE_LABEL_CHARS) {
            throw new StartListFormatException("Ungültiger Dateiname");
        }
        return name;
    }

    private static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String text = value;
        while (!text.isEmpty() && text.charAt(0) == BOM) {
            text = text.substring(1);
        }
        return text.strip();
    }
}
