package de.winlaufen.web.bridge.source.winlaufen;

import org.junit.jupiter.api.Test;
import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Vector;
import static org.junit.jupiter.api.Assertions.*;

class ProtocolReaderTest {
    @Test void readsRealRunningFixtureIncludingHandleReuse() throws Exception {
        List<ClockValue> clocks = new ArrayList<>();
        List<ResultBlock> blocks = new ArrayList<>();
        try (var source = getClass().getResourceAsStream("/protocol/running/server-stream.bin");
             var input = new ObjectInputStream(source)) {
            var reader = new WinLaufenProtocolReader(input, clocks::add, blocks::add);
            while (true) try { reader.readNext(); } catch (EOFException done) { break; }
        }
        assertEquals(91, clocks.size());
        assertEquals(7, blocks.size());
        assertEquals(List.of("Rang", "StNr", "Name, Vorname", "Verein", "Vbd", "Laufzeit", "Rückstand"), blocks.get(0).headers());
        assertEquals("TSCHARNKE Tim", blocks.get(6).rows().get(2).get(2));
        assertEquals(2, blocks.get(6).currentFinishIndex());
    }

    @Test void consumesNarrowVectorMessage() throws Exception {
        byte[] bytes = stream(out -> { Vector<String> message = new Vector<>(); message.add("Hallo"); message.add("nachricht"); out.writeObject(message); out.writeObject("Uhr10:00:00"); });
        List<ClockValue> clocks = new ArrayList<>();
        List<String> messages = new ArrayList<>();
        try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            var reader = new WinLaufenProtocolReader(input, clocks::add, ignored -> {}, messages::add); reader.readNext(); reader.readNext();
        }
        assertEquals(List.of("Hallo"), messages);
        assertEquals("10:00:00", clocks.getFirst().wireValue());
    }

    @Test void publishesEveryClockTelegramUnchangedWithoutComparingValues() throws Exception {
        byte[] bytes = stream(out -> {
            out.writeObject("Uhr01:23:45");
            out.writeObject("Uhr01:23:45");
            out.writeObject("Uhr08:00:10");
            out.writeObject("Uhr07:15:00");
            out.writeObject("Uhr01:00:00");
            out.writeObject("Uhr20:00:00");
            out.writeObject("Uhr23:59:59");
            out.writeObject("Uhr00:00:00");
            out.writeObject("Uhr99:99:99");
        });
        List<ClockValue> clocks = new ArrayList<>();
        try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            var reader = new WinLaufenProtocolReader(input, clocks::add, ignored -> {});
            for (int i = 0; i < 9; i++) reader.readNext();
        }
        assertEquals(List.of("01:23:45", "01:23:45", "08:00:10", "07:15:00", "01:00:00",
                        "20:00:00", "23:59:59", "00:00:00", "99:99:99"),
                clocks.stream().map(ClockValue::wireValue).toList());
    }

    @Test void longLegitimateClockStreamHasNoCumulativeLifetimeLimit() throws Exception {
        byte[] bytes = stream(out -> {
            for (int i = 0; i < 25_000; i++) out.writeObject("Uhr" + String.format("%02d:%02d:%02d", i % 100, (i / 100) % 100, (i / 10_000) % 100));
        });
        int[] count = {0};
        try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            var reader = new WinLaufenProtocolReader(input, ignored -> count[0]++, ignored -> {});
            for (int i = 0; i < 25_000; i++) reader.readNext();
        }
        assertEquals(25_000, count[0]);
    }

    /**
     * #108: a clock telegram once came as primitive block data (TC_BLOCKDATA, 14 bytes) right after
     * a result block. The reader skips exactly these bytes, reports them as rejected, and the next
     * object reads normally instead of the connection being dropped.
     */
    @Test void skipsBlockDataBetweenObjectsAndReadsOn() throws Exception {
        byte[] observed = {0x74, 0x00, 0x0b, 'U', 'h', 'r', '2', '3', ':', '4', '2', ':', '1', '1'};
        byte[] bytes = stream(out -> {
            out.writeObject("Uhr23:42:10");
            out.write(observed);
            out.writeObject("Uhr23:42:12");
        });
        assertTrue(indexOf(bytes, new byte[]{0x77, 0x0e, 0x74, 0x00, 0x0b}) > 0, "the stream holds TC_BLOCKDATA of 14 bytes");
        List<ClockValue> clocks = new ArrayList<>();
        try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            var reader = new WinLaufenProtocolReader(input, clocks::add, ignored -> {});
            reader.readNext();
            var rejected = assertThrows(WinLaufenProtocolReader.ProtocolException.class, reader::readNext);
            assertTrue(rejected.getMessage().contains("14 bytes"), rejected.getMessage());
            reader.readNext();
            assertThrows(EOFException.class, reader::readNext);
        }
        assertEquals(List.of("23:42:10", "23:42:12"), clocks.stream().map(ClockValue::wireValue).toList(),
                "the content of the block data is not interpreted");
    }

    private static int indexOf(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= haystack.length; i++) {
            for (int j = 0; j < needle.length; j++) if (haystack[i + j] != needle[j]) continue outer;
            return i;
        }
        return -1;
    }

    /**
     * #118: with „Uhrzeit vom Zeitmessgerät einblenden“ WinLaufen sends the first seven characters
     * of a timing device line as a clock telegram (observed with an ALGE Timy emulator). It is
     * rejected on its own; the result block after it is read in full.
     */
    @Test void aClockTelegramInAnotherFormNeverSwallowsTheFollowingBlock() throws Exception {
        String[] classes = {"Herren"};
        String[] headers = {"Rang", "StNr", "Name, Vorname", "Laufzeit"};
        byte[] bytes = stream(out -> {
            out.writeObject("Uhr14:46:0");
            writeBlock(out, classes, new Object[][]{{"1", "7", "Muster, Max", "0:12:34.5"}}, headers);
            out.writeObject("Uhr14:46:1");
            out.writeObject("Uhr14:46:1");
            writeBlock(out, classes, new Object[][]{{"1", "8", "Beispiel, Ben", "0:12:40.1"}}, headers);
        });
        List<ResultBlock> blocks = new ArrayList<>();
        List<ClockValue> clocks = new ArrayList<>();
        int rejected = 0;
        try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            var reader = new WinLaufenProtocolReader(input, clocks::add, blocks::add);
            while (true) {
                try {
                    reader.readNext();
                } catch (WinLaufenProtocolReader.ProtocolException expected) {
                    assertTrue(expected.getMessage().startsWith("Unrecognized clock telegram"), expected.getMessage());
                    rejected++;
                } catch (EOFException done) {
                    break;
                }
            }
        }
        assertEquals(List.of("7", "8"), blocks.stream().map(block -> block.rows().get(0).get(1)).toList(),
                "no result block is lost");
        assertEquals(3, rejected, "each device telegram is rejected on its own");
        assertTrue(clocks.isEmpty(), "the shortened form is not shown as competition time");
    }

    private static void writeBlock(ObjectOutputStream out, String[] classes, Object[][] rows, String[] headers) throws Exception {
        out.writeObject("Standardwettkampf"); out.writeObject(1); out.writeObject(classes.length); out.writeObject(classes);
        out.writeObject(new int[classes.length]); out.writeObject(0); out.writeObject(0); out.writeObject(0); out.writeObject(0);
        for (Object[] row : rows) out.writeObject(row);
        out.writeObject("tabelle"); out.writeObject(headers); out.writeObject("ende");
    }

    @Test void invalidBlockNeverPublishes() throws Exception {
        byte[] bytes = stream(out -> { out.writeObject("Standardwettkampf"); out.writeObject(1); out.writeObject(1); out.writeObject(new String[]{"Klasse"}); out.writeObject(new int[]{0}); out.writeObject(0); out.writeObject(0); out.writeObject(0); out.writeObject(0); out.writeObject(new Object[]{"1"}); out.writeObject("falsch"); });
        List<ResultBlock> blocks = new ArrayList<>();
        try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            var reader = new WinLaufenProtocolReader(input, ignored -> {}, blocks::add);
            assertThrows(WinLaufenProtocolReader.ProtocolException.class, reader::readNext);
        }
        assertTrue(blocks.isEmpty());
    }

    /** An empty table points to no row with -1 (DSV sprint after "n", WinSpringen trial round); -2 stays invalid. */
    @Test void anEmptyTableWithPointerMinusOneIsRead() throws Exception {
        for (int pointer : new int[] {-1, -2}) {
            byte[] bytes = stream(out -> { out.writeObject("Sprungwettkampf"); out.writeObject(1); out.writeObject(1); out.writeObject(new String[]{"S15 m"}); out.writeObject(new int[]{0}); out.writeObject(0); out.writeObject(0); out.writeObject(0); out.writeObject(pointer); out.writeObject("tabelle"); out.writeObject(new String[]{"Rang", "StNr", "Total"}); out.writeObject("ende"); });
            List<ResultBlock> blocks = new ArrayList<>();
            try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
                var reader = new WinLaufenProtocolReader(input, ignored -> {}, blocks::add);
                if (pointer == -1) {
                    reader.readNext();
                    assertEquals(1, blocks.size());
                    assertTrue(blocks.get(0).rows().isEmpty());
                    assertEquals(-1, blocks.get(0).currentFinishIndex());
                } else {
                    assertThrows(WinLaufenProtocolReader.ProtocolException.class, reader::readNext);
                    assertTrue(blocks.isEmpty());
                }
            }
        }
    }

    @Test void pointerMinusOneWithRowsIsRejected() throws Exception {
        for (int pointer : new int[] {0, -1}) {
            byte[] bytes = stream(out -> { out.writeObject("Sprungwettkampf"); out.writeObject(1); out.writeObject(1); out.writeObject(new String[]{"S15 m"}); out.writeObject(new int[]{0}); out.writeObject(0); out.writeObject(0); out.writeObject(1); out.writeObject(pointer); out.writeObject(new String[]{"1", "7", "100.0"}); out.writeObject("tabelle"); out.writeObject(new String[]{"Rang", "StNr", "Total"}); out.writeObject("ende"); });
            List<ResultBlock> blocks = new ArrayList<>();
            try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
                var reader = new WinLaufenProtocolReader(input, ignored -> {}, blocks::add);
                if (pointer == 0) {
                    reader.readNext();
                    assertEquals(1, blocks.size());
                } else {
                    assertThrows(WinLaufenProtocolReader.ProtocolException.class, reader::readNext);
                    assertTrue(blocks.isEmpty());
                }
            }
        }
    }

    @Test void filterRejectsUndocumentedType() throws Exception {
        byte[] bytes = stream(out -> out.writeObject(new java.util.HashMap<>()));
        try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            input.setObjectInputFilter(WinLaufenObjectFilter.create());
            assertThrows(InvalidClassException.class, input::readObject);
        }
    }

    @Test void syntheticBiathlonContractUsesValuesDocumentedByMidstreamCaptureEvidence() throws Exception {
        var results = new ArrayList<ResultBlock>();
        byte[] bytes = blockStream(new String[]{"U15"}, new Object[][]{{"1","101","KREISSL Tommy","Verein","Vbd","1 0 2 0 ","3:30:35.1","0:00:00.0"}},
                new String[]{"Rang","StNr","Name, Vorname","Verein","Vbd","Schießen","Gesamtzeit","Rückstand"});
        try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            new WinLaufenProtocolReader(input, ignored -> {}, results::add).readNext();
        }
        assertEquals("Schießen", results.getFirst().headers().get(5));
        assertEquals("1 0 2 0 ", results.getFirst().rows().getFirst().get(5));
        assertEquals("KREISSL Tommy", results.getFirst().rows().getFirst().get(2));
    }

    /**
     * #177: a class name WinLaufen sends with spaces at its edge is one text everywhere — in the
     * classes of the live state and in the finish hints — and equals the start list's className,
     * which is stripped too. Table cells keep their spaces.
     */
    @Test void classNamesLoseTheSpacesAtTheirEdgeAndTableCellsKeepThem() throws Exception {
        var results = new ArrayList<ResultBlock>();
        byte[] bytes = blockStream(new String[]{"Jugend II weiblich – AK 18/19 ", " Männer"},
                new Object[][]{{"1", "7", "MUSTER Eva", "2 1   ", "21:13.4"}},
                new String[]{"Rang", "StNr", "Name, Vorname", "Schießen", "Gesamtzeit"});
        try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            new WinLaufenProtocolReader(input, ignored -> {}, results::add).readNext();
        }
        ResultBlock block = results.getFirst();
        assertArrayEquals(new String[]{"Jugend II weiblich – AK 18/19", "Männer"}, block.classNames());
        assertEquals("2 1   ", block.rows().getFirst().get(3));

        var store = new de.winlaufen.web.bridge.state.CanonicalStateStore(
                de.winlaufen.web.contract.PresentationConfig.defaults(), null);
        store.result(block);
        var state = store.get().state();
        assertEquals("Jugend II weiblich – AK 18/19", state.competition().classes().getFirst().name());
        assertEquals("Jugend II weiblich – AK 18/19",
                state.finishHistory().hints().getFirst().className());
        assertEquals("Jugend II weiblich – AK 18/19", new de.winlaufen.web.bridge.startlist.StartListEntry(
                "7", "Jugend II weiblich – AK 18/19 ", "", "", "", "", "", "", "", "", "").className());
    }

    @Test void legacyClockUsesLogicalVectorSizeAndSharesStreamWithMessagesAndResults() throws Exception {
        Vector<String> legacy = new Vector<>(10);
        legacy.add("09:33:50");
        assertEquals(1, legacy.size());
        assertEquals(10, legacy.capacity());
        byte[] bytes = stream(out -> {
            out.writeObject(legacy);
            out.writeObject(new Vector<>(List.of("Hallo", "nachricht")));
            out.writeObject("Standardwettkampf");
            out.writeObject(1);
            out.writeObject(1);
            out.writeObject(new String[]{"Klasse"});
            out.writeObject(new int[]{0});
            out.writeObject(0);
            out.writeObject(0);
            out.writeObject(0);
            out.writeObject(0);
            out.writeObject(new Object[]{"1"});
            out.writeObject("tabelle");
            out.writeObject(new String[]{"Rang"});
            out.writeObject("ende");
            out.writeObject("Uhr09:33:51");
            out.writeObject(legacy); // Reused serialization handle on the same stream.
        });
        var store = new de.winlaufen.web.bridge.state.CanonicalStateStore(
                de.winlaufen.web.contract.PresentationConfig.defaults(), null);
        try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            var reader = new WinLaufenProtocolReader(input,
                    clock -> store.clock(clock.wireValue()), store::result, store::message);
            reader.readNext();
            assertEquals("09:33:50", store.get().state().clock());
            assertEquals(de.winlaufen.web.contract.SourceHealth.CONNECTED,
                    store.get().state().sourceHealth());
            reader.readNext();
            reader.readNext();
            var before = store.get().state();
            reader.readNext();
            assertEquals("09:33:51", store.get().state().clock());
            reader.readNext();
            var after = store.get().state();
            assertEquals("09:33:50", after.clock());
            assertEquals("Hallo", after.message());
            assertEquals(List.of(List.of("1")),
                    after.competition().classes().getFirst().snapshot().rows());
            assertEquals(before.competition(), after.competition());
            assertEquals(before.currentFinish(), after.currentFinish());
        }
    }

    @Test void rejectsVectorsOutsideExactLegacyClockShape() throws Exception {
        List<Vector<?>> invalid = List.of(
                new Vector<>(), new Vector<>(List.of("foo")),
                new Vector<>(List.of("09:33:50", "foo")), new Vector<>(List.of(123)),
                new Vector<>(java.util.Collections.singletonList(null)),
                new Vector<>(List.of("9:33:50")), new Vector<>(List.of("09:3:50")),
                new Vector<>(List.of("09:33:5")), new Vector<>(List.of("09:33:50\n")),
                new Vector<>(List.of(" 09:33:50")), new Vector<>(List.of("09:33:50 ")),
                new Vector<>(List.of("Uhr09:33:50")), new Vector<>(List.of("AA:33:50")));
        for (Vector<?> vector : invalid) {
            byte[] bytes = stream(out -> out.writeObject(vector));
            try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
                var reader = new WinLaufenProtocolReader(input,
                        ignored -> fail("Unexpected clock"), ignored -> fail("Unexpected result"),
                        ignored -> fail("Unexpected message"));
                assertThrows(WinLaufenProtocolReader.ProtocolException.class, reader::readNext);
            }
        }
    }

    private static byte[] blockStream(String[] classes, Object[][] rows, String[] headers) throws Exception {
        return stream(out -> { out.writeObject("Standardwettkampf"); out.writeObject(1); out.writeObject(classes.length); out.writeObject(classes); out.writeObject(new int[classes.length]); out.writeObject(0); out.writeObject(0); out.writeObject(0); out.writeObject(0); for (Object[] row : rows) out.writeObject(row); out.writeObject("tabelle"); out.writeObject(headers); out.writeObject("ende"); });
    }
    private static byte[] stream(Writer writer) throws Exception {
        var bytes = new ByteArrayOutputStream(); try (var output = new ObjectOutputStream(bytes)) { writer.write(output); } return bytes.toByteArray();
    }
    @FunctionalInterface private interface Writer { void write(ObjectOutputStream output) throws Exception; }
}
