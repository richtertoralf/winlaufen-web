package de.winlaufen.web.bridge.startlist.wtk;

import de.winlaufen.web.bridge.startlist.StartListFormatException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Vector;
import java.util.zip.GZIPInputStream;

/**
 * Reads the top-level objects of a WinLaufen competition file ({@code .wtk}).
 *
 * <p>A WTK file is GZIP-compressed Java serialization of plain JDK types: nested {@link Vector}s
 * and {@link Hashtable}s holding strings, numbers and booleans, one object after the other. It has
 * no field names; the meaning of a value lies only in its position (see
 * {@code docs/WINLAUFEN_PROTOCOL.md}, section on the competition file).
 *
 * <p>The file comes from the operator, so it is untrusted input. Deserialization therefore runs
 * with an allowlist of exactly the types observed in real files and with bounds on depth, array
 * length and object count. Any other class is rejected before it is instantiated. The same
 * technique protects the TCP 4444 reader ({@code WinLaufenObjectFilter}); the type list differs
 * because the competition file also contains hashtables, booleans and decimal numbers.
 */
public final class WtkReader {

    /** GZIP magic bytes, the first two bytes of every WTK file. */
    private static final int GZIP_MAGIC_1 = 0x1F;
    private static final int GZIP_MAGIC_2 = 0x8B;

    /**
     * Upper bound of the unpacked file. Observed files unpack to about 100 KB for a few dozen
     * participants; the bound leaves room for several thousand without allowing a GZIP bomb.
     */
    static final int MAX_UNPACKED_BYTES = 64 * 1024 * 1024;

    /** At most this many top-level objects; real files have 27 plus one per extra competition. */
    static final int MAX_TOP_LEVEL_OBJECTS = 256;

    static final long MAX_DEPTH = 64;
    static final long MAX_ARRAY_LENGTH = 200_000;
    static final long MAX_REFERENCES = 5_000_000;

    private static final Set<Class<?>> ALLOWED = Set.of(
            String.class, Integer.class, Double.class, Boolean.class, Number.class,
            BigDecimal.class, BigInteger.class, Vector.class, Hashtable.class,
            Object[].class, String[].class, String[][].class, Vector[].class,
            byte[].class, int[].class, double[].class, boolean[].class,
            // Hashtable.readObject checks the size of its internal table with this array type.
            Map.Entry[].class);

    private static final ObjectInputFilter FILTER = info -> {
        if (info.depth() > MAX_DEPTH || info.arrayLength() > MAX_ARRAY_LENGTH
                || info.references() > MAX_REFERENCES) {
            return ObjectInputFilter.Status.REJECTED;
        }
        Class<?> type = info.serialClass();
        if (type == null) {
            return ObjectInputFilter.Status.UNDECIDED;
        }
        return ALLOWED.contains(type) ? ObjectInputFilter.Status.ALLOWED
                : ObjectInputFilter.Status.REJECTED;
    };

    private WtkReader() {
    }

    /** Whether {@code data} starts like a WTK file (GZIP). */
    public static boolean looksLikeWtk(byte[] data) {
        return data.length >= 2 && (data[0] & 0xFF) == GZIP_MAGIC_1
                && (data[1] & 0xFF) == GZIP_MAGIC_2;
    }

    /**
     * The top-level objects of the file in their order.
     *
     * @throws StartListFormatException if the file is not a readable WTK file
     */
    public static List<Object> read(byte[] data) {
        if (!looksLikeWtk(data)) {
            throw new StartListFormatException("Keine WinLaufen-Wettkampfdatei (.wtk)");
        }
        byte[] unpacked = unpack(data);
        List<Object> objects = new ArrayList<>();
        try (ObjectInputStream input = new ObjectInputStream(new ByteArrayInputStream(unpacked))) {
            input.setObjectInputFilter(FILTER);
            while (true) {
                if (objects.size() >= MAX_TOP_LEVEL_OBJECTS) {
                    throw new StartListFormatException("Wettkampfdatei hat zu viele Objekte");
                }
                try {
                    objects.add(input.readObject());
                } catch (EOFException end) {
                    break;
                }
            }
        } catch (IOException | ClassNotFoundException | RuntimeException ex) {
            if (ex instanceof StartListFormatException format) {
                throw format;
            }
            throw new StartListFormatException("Wettkampfdatei nicht lesbar: "
                    + ex.getClass().getSimpleName());
        }
        if (objects.isEmpty()) {
            throw new StartListFormatException("Wettkampfdatei ist leer");
        }
        return objects;
    }

    private static byte[] unpack(byte[] data) {
        try (InputStream input = new GZIPInputStream(new ByteArrayInputStream(data))) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = input.read(buffer)) != -1) {
                if (output.size() + read > MAX_UNPACKED_BYTES) {
                    throw new StartListFormatException("Wettkampfdatei ist entpackt größer als "
                            + MAX_UNPACKED_BYTES + " Bytes");
                }
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        } catch (IOException ex) {
            throw new StartListFormatException("Wettkampfdatei nicht entpackbar");
        }
    }
}
