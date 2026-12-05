package de.winlaufen.web.bridge.startlist.wtk;

import de.winlaufen.web.bridge.startlist.StartListFormatException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Vector;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * #158: the competition file is untrusted input. Only the JDK types of real files are
 * deserialized, and the unpacked size is bounded.
 */
class WtkReaderTest {

    private static byte[] wtk(Object... objects) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream output = new ObjectOutputStream(new GZIPOutputStream(bytes))) {
            for (Object object : objects) {
                output.writeObject(object);
            }
        }
        return bytes.toByteArray();
    }

    @Test
    void readsTheAllowedTypesInOrder() throws IOException {
        Vector<Object> vector = new Vector<>(List.of("Text", 7, 1.5, true));
        List<Object> objects = WtkReader.read(wtk(vector, "zwei"));

        assertEquals(List.of(vector, "zwei"), objects);
    }

    @Test
    void rejectsAnyOtherClassBeforeCreatingIt() throws IOException {
        byte[] data = wtk(new ArrayList<>(List.of("x")));

        StartListFormatException error = assertThrows(StartListFormatException.class,
                () -> WtkReader.read(data));
        assertTrue(error.getMessage().contains("nicht lesbar"), error.getMessage());
    }

    @Test
    void rejectsAFileThatUnpacksBeyondTheBound() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (OutputStream output = new GZIPOutputStream(bytes)) {
            byte[] zeros = new byte[1024 * 1024];
            for (int index = 0; index <= WtkReader.MAX_UNPACKED_BYTES / zeros.length; index++) {
                output.write(zeros);
            }
        }

        StartListFormatException error = assertThrows(StartListFormatException.class,
                () -> WtkReader.read(bytes.toByteArray()));
        assertTrue(error.getMessage().contains("größer"), error.getMessage());
    }

    @Test
    void rejectsADecimalWhosePlainFormWouldBeGigantic() {
        assertEquals("12.5", WtkFile.text(new java.math.BigDecimal("12.5")));
        assertThrows(StartListFormatException.class,
                () -> WtkFile.text(new java.math.BigDecimal("1E+1000000000")));
        assertThrows(StartListFormatException.class,
                () -> WtkFile.text(new java.math.BigDecimal("1E-1000000000")));
    }

    @Test
    void rejectsAFileThatIsNoGzip() {
        StartListFormatException error = assertThrows(StartListFormatException.class,
                () -> WtkReader.read("StNr;Klasse".getBytes()));
        assertTrue(error.getMessage().contains(".wtk"), error.getMessage());
    }
}
