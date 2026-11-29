package de.winlaufen.web.contract;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The bridges a live server accepts, as a small text file the application manages.
 *
 * <p>One line per approved bridge: the {@link BridgeKey#hash(String) key hash}, its short id and
 * an optional name. Lines starting with {@code #} are comments. Nothing in the file is a usable
 * key. The live server only reads it; {@code winlaufen-web --approve/--revoke} and the installer,
 * on a single computer, write it.
 *
 * <p>Writing replaces the file atomically and keeps its owner, group and permissions, because
 * the administrator writes it and the service account only reads it.
 */
public final class BridgeApprovals {

    /** One approved bridge. {@code name} is what the bridge called itself; it is only shown. */
    public record Approval(String hash, String id, String name) {
        public Approval {
            if (!BridgeKey.isHash(hash)) {
                throw new IllegalArgumentException("Ungültiger Schlüssel-Hash");
            }
            id = BridgeKey.idOfHash(hash);
            name = cleanName(name);
        }
    }

    private static final int MAX_NAME_CHARS = 64;
    private static final Pattern NAME_DROP = Pattern.compile("[^A-Za-z0-9._ -]");
    private static final String HEADER = "# Freigegebene Bridges. Verwaltet mit winlaufen-web --approve und"
            + " --revoke; je Zeile Hash des Schlüssels, Kennung, Name. Enthält keinen verwendbaren Schlüssel.";

    private BridgeApprovals() { }

    /** A missing file is an empty list, not an error: a fresh live server has approved nobody. */
    public static List<Approval> read(Path file) throws IOException {
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (NoSuchFileException missing) {
            return List.of();
        }
        Map<String, Approval> approvals = new LinkedHashMap<>();
        for (String line : lines) {
            String text = line.strip();
            if (text.isEmpty() || text.startsWith("#")) {
                continue;
            }
            String[] parts = text.split("\\s+", 3);
            if (!BridgeKey.isHash(parts[0])) {
                continue;
            }
            approvals.putIfAbsent(parts[0], new Approval(parts[0], null, parts.length == 3 ? parts[2] : ""));
        }
        return List.copyOf(approvals.values());
    }

    /** Adds a bridge; an already approved hash keeps its entry. */
    public static List<Approval> add(Path file, Approval approval) throws IOException {
        List<Approval> approvals = new ArrayList<>(read(file));
        if (approvals.stream().noneMatch(existing -> existing.hash().equals(approval.hash()))) {
            approvals.add(approval);
            write(file, approvals);
        }
        return List.copyOf(approvals);
    }

    /** Removes the bridge with this short id; empty when there was none. */
    public static Optional<Approval> remove(Path file, String id) throws IOException {
        String wanted = BridgeKey.normalizeId(id);
        List<Approval> approvals = new ArrayList<>(read(file));
        Optional<Approval> removed = approvals.stream().filter(entry -> entry.id().equals(wanted)).findFirst();
        if (removed.isPresent()) {
            approvals.remove(removed.get());
            write(file, approvals);
        }
        return removed;
    }

    static String cleanName(String name) {
        String text = name == null ? "" : NAME_DROP.matcher(name).replaceAll("").strip();
        return text.length() > MAX_NAME_CHARS ? text.substring(0, MAX_NAME_CHARS) : text;
    }

    private static void write(Path file, List<Approval> approvals) throws IOException {
        StringBuilder text = new StringBuilder(HEADER).append('\n');
        for (Approval approval : approvals) {
            text.append(approval.hash()).append(' ').append(approval.id());
            if (!approval.name().isEmpty()) {
                text.append(' ').append(approval.name());
            }
            text.append('\n');
        }
        Path directory = file.toAbsolutePath().getParent();
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, ".bridges", ".tmp");
        try {
            Files.writeString(temporary, text, StandardCharsets.UTF_8);
            keepAttributes(file, temporary);
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /** A new file is readable by owner and group only; an existing one keeps what it had. */
    private static void keepAttributes(Path file, Path temporary) throws IOException {
        PosixFileAttributeView target = Files.getFileAttributeView(temporary, PosixFileAttributeView.class);
        if (target == null) {
            return;
        }
        if (!Files.exists(file)) {
            target.setPermissions(PosixFilePermissions.fromString("rw-r-----"));
            return;
        }
        PosixFileAttributeView source = Files.getFileAttributeView(file, PosixFileAttributeView.class);
        Set<PosixFilePermission> permissions = source.readAttributes().permissions();
        GroupPrincipal group = source.readAttributes().group();
        target.setPermissions(permissions);
        try {
            target.setGroup(group);
            target.setOwner(source.getOwner());
        } catch (IOException | UnsupportedOperationException notPermitted) {
            // Without the right to change owner or group the file keeps the writer's; the
            // permissions still never grant more than before.
        }
    }
}
