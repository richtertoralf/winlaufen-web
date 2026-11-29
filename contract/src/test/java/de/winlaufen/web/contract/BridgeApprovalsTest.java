package de.winlaufen.web.contract;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class BridgeApprovalsTest {

    @Test
    void aMissingFileApprovesNobody(@TempDir Path dir) throws Exception {
        assertTrue(BridgeApprovals.read(dir.resolve("live-server-bridges")).isEmpty());
    }

    @Test
    void addAndRemoveByShortIdWithoutEverStoringTheKey(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("live-server-bridges");
        String key = BridgeKey.generate();
        BridgeApprovals.add(file, new BridgeApprovals.Approval(BridgeKey.hash(key), null, "Zeitnahme-PC"));
        BridgeApprovals.add(file, new BridgeApprovals.Approval(BridgeKey.hash(key), null, "zweimal"));

        List<BridgeApprovals.Approval> approvals = BridgeApprovals.read(file);
        assertEquals(1, approvals.size(), "an approved key is not added twice");
        assertEquals(BridgeKey.id(key), approvals.get(0).id());
        assertEquals("Zeitnahme-PC", approvals.get(0).name());
        assertFalse(Files.readString(file).contains(key), "the file holds no usable key");

        assertTrue(BridgeApprovals.remove(file, BridgeKey.id(key).toLowerCase()).isPresent());
        assertTrue(BridgeApprovals.read(file).isEmpty());
        assertTrue(BridgeApprovals.remove(file, BridgeKey.id(key)).isEmpty());
    }

    @Test
    void writingKeepsThePermissionsOfTheExistingFile(@TempDir Path dir) throws Exception {
        assumeTrue(java.nio.file.FileSystems.getDefault().supportedFileAttributeViews().contains("posix"),
                "POSIX file permissions only; Windows keeps the rights of the folder");
        Path file = dir.resolve("live-server-bridges");
        BridgeApprovals.add(file, new BridgeApprovals.Approval(BridgeKey.hash("a-key-1234"), null, ""));
        assertEquals("rw-r-----", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)),
                "a new file is readable by owner and group only");
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));

        BridgeApprovals.add(file, new BridgeApprovals.Approval(BridgeKey.hash("b-key-1234"), null, ""));

        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)));
        assertEquals(2, BridgeApprovals.read(file).size());
    }

    @Test
    void namesFromTheSenderAreLimitedToPlainText(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("live-server-bridges");
        BridgeApprovals.add(file, new BridgeApprovals.Approval(BridgeKey.hash("a-key-1234"), null,
                "<script>x</script>\n" + "y".repeat(100)));
        String name = BridgeApprovals.read(file).get(0).name();
        assertFalse(name.contains("<") || name.contains("\n"));
        assertTrue(name.length() <= 64);
    }

    @Test
    void foreignAndBrokenLinesAreIgnored(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("live-server-bridges");
        String hash = BridgeKey.hash("a-key-1234");
        Files.writeString(file, "# Kommentar\n\nkein-hash XXXX-XXXX Name\n" + hash + " FALSCH-ID Ein Name\n");
        List<BridgeApprovals.Approval> approvals = BridgeApprovals.read(file);
        assertEquals(1, approvals.size());
        assertEquals(BridgeKey.idOfHash(hash), approvals.get(0).id(), "the id always follows from the hash");
    }
}
