package de.winlaufen.web.liveserver.web;

import de.winlaufen.web.contract.BridgeApprovals;
import de.winlaufen.web.contract.BridgeKey;
import de.winlaufen.web.liveserver.config.LiveServerConfig;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Decides whether a bridge may write (#14).
 *
 * <p>A bridge creates its own key. The live server accepts it only after the operator approved it
 * once with {@code winlaufen-web --approve <id>}; on a single computer the installer does that.
 * Until then the connection is answered with "approval pending" and nothing it sends is taken
 * over. An unknown key is remembered as a pending request — bounded and expiring — so that
 * {@code winlaufen-web --status} can show it with its short id. The network a bridge connects
 * from plays no part (ADR-005, point 5).
 *
 * <p>A key configured explicitly as {@code winlaufen.live.secret} stays accepted, so that an
 * existing installation with an own secret keeps working. The known prototype secret is never
 * accepted and never offered for approval (#34).
 */
public final class BridgeAuthorization {

    /** What the handshake does with a presented key. */
    public enum Decision { ACCEPT, PENDING, REJECT }

    /** One pending request, as shown to the operator. {@code name} comes from the sender. */
    public record Pending(String hash, String id, String name, Instant lastSeen) { }

    static final int MAX_PENDING = 10;
    static final Duration PENDING_EXPIRY = Duration.ofHours(24);
    private static final Duration PENDING_REFRESH = Duration.ofMinutes(1);
    private static final String LEGACY = "legacy";

    private final Path approvalsFile;
    private final Path pendingFile;
    private final String legacySecret;
    private final Clock clock;
    private final Map<String, Pending> pending = new LinkedHashMap<>();
    private Set<String> approved = Set.of();
    private FileTime approvedVersion;

    public BridgeAuthorization(Path approvalsFile, Path pendingFile, String legacySecret, Clock clock) {
        this.approvalsFile = approvalsFile;
        this.pendingFile = pendingFile;
        this.legacySecret = legacySecret == null || LiveServerConfig.DEFAULT_INGEST_SECRET.equals(legacySecret)
                ? null : legacySecret;
        this.clock = clock;
    }

    /** Accepts exactly one explicitly configured key; development and tests. */
    public static BridgeAuthorization secret(String secret) {
        return new BridgeAuthorization(null, null, secret, Clock.systemUTC());
    }

    public static BridgeAuthorization of(LiveServerConfig config) {
        return new BridgeAuthorization(config.approvalsFile(), config.pendingFile(), config.ingestSecret(),
                Clock.systemUTC());
    }

    /**
     * @return the decision and, for {@link Decision#ACCEPT}, the hash the session is bound to; a
     *         revocation ends exactly the sessions of that hash
     */
    public synchronized Result check(String authorization, String bridgeName) {
        String key = bearer(authorization);
        if (key == null || LiveServerConfig.DEFAULT_INGEST_SECRET.equals(key)) {
            return new Result(Decision.REJECT, null, null);
        }
        if (legacySecret != null && MessageDigest.isEqual(legacySecret.getBytes(StandardCharsets.UTF_8),
                key.getBytes(StandardCharsets.UTF_8))) {
            return new Result(Decision.ACCEPT, LEGACY, null);
        }
        if (approvalsFile == null) {
            // Without an approval list there is nothing an operator could approve.
            return new Result(Decision.REJECT, null, null);
        }
        String hash = BridgeKey.hash(key);
        reloadApprovals();
        if (approved.contains(hash)) {
            pending.remove(hash);
            return new Result(Decision.ACCEPT, hash, BridgeKey.idOfHash(hash));
        }
        remember(hash, bridgeName);
        return new Result(Decision.PENDING, null, BridgeKey.idOfHash(hash));
    }

    /** False once the operator revoked the key of a running session. */
    public synchronized boolean stillApproved(String hash) {
        if (LEGACY.equals(hash)) {
            return legacySecret != null;
        }
        reloadApprovals();
        return approved.contains(hash);
    }

    public synchronized List<Pending> pending() {
        expire();
        return List.copyOf(pending.values());
    }

    public record Result(Decision decision, String hash, String id) { }

    private static String bearer(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return null;
        }
        String key = authorization.substring("Bearer ".length());
        return key.isEmpty() ? null : key;
    }

    private void reloadApprovals() {
        if (approvalsFile == null) {
            return;
        }
        try {
            FileTime version = Files.getLastModifiedTime(approvalsFile);
            if (version.equals(approvedVersion)) {
                return;
            }
            approved = BridgeApprovals.read(approvalsFile).stream()
                    .map(BridgeApprovals.Approval::hash).collect(Collectors.toUnmodifiableSet());
            approvedVersion = version;
        } catch (NoSuchFileException missing) {
            approved = Set.of();
            approvedVersion = null;
        } catch (IOException | RuntimeException unreadable) {
            // Fail closed for writing only: an unreadable list approves nobody. Reading, the
            // viewer and the browser WebSocket are not affected.
            approved = Set.of();
            approvedVersion = null;
        }
    }

    private void remember(String hash, String bridgeName) {
        Instant now = clock.instant();
        expire();
        Pending previous = pending.get(hash);
        if (previous != null && Duration.between(previous.lastSeen(), now).compareTo(PENDING_REFRESH) < 0) {
            return;
        }
        pending.remove(hash);
        pending.put(hash, new Pending(hash, BridgeKey.idOfHash(hash), cleanName(bridgeName), now));
        while (pending.size() > MAX_PENDING) {
            pending.remove(pending.values().stream()
                    .min(Comparator.comparing(Pending::lastSeen)).orElseThrow().hash());
        }
        writePending();
    }

    private void expire() {
        Instant oldest = clock.instant().minus(PENDING_EXPIRY);
        pending.values().removeIf(entry -> entry.lastSeen().isBefore(oldest));
    }

    private static String cleanName(String name) {
        String text = name == null ? "" : name.replaceAll("[^A-Za-z0-9._ -]", "").strip();
        return text.length() > 64 ? text.substring(0, 64) : text;
    }

    /**
     * The pending requests live in this process; the file only lets {@code winlaufen-web --status}
     * and {@code --approve} see them. It holds hashes, ids and names, no usable key.
     */
    private void writePending() {
        if (pendingFile == null) {
            return;
        }
        StringBuilder text = new StringBuilder("# Ausstehende Bridges; geschrieben vom Live Server."
                + " Je Zeile Hash, Kennung, zuletzt gesehen, Name.\n");
        for (Pending entry : pending.values()) {
            text.append(entry.hash()).append(' ').append(entry.id()).append(' ').append(entry.lastSeen());
            if (!entry.name().isEmpty()) {
                text.append(' ').append(entry.name());
            }
            text.append('\n');
        }
        try {
            Path directory = pendingFile.toAbsolutePath().getParent();
            Files.createDirectories(directory);
            Path temporary = Files.createTempFile(directory, ".pending", ".tmp");
            try {
                Files.writeString(temporary, text, StandardCharsets.UTF_8);
                try {
                    Files.move(temporary, pendingFile, StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temporary, pendingFile, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException e) {
            System.err.println("WARNUNG: Ausstehende Bridges konnten nicht geschrieben werden: " + e.getMessage());
        }
    }

    /** Reads the pending file written by a running live server; the command-line side. */
    public static List<Pending> readPending(Path file) throws IOException {
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (NoSuchFileException missing) {
            return List.of();
        }
        List<Pending> entries = new ArrayList<>();
        for (String line : lines) {
            String[] parts = line.strip().split("\\s+", 4);
            if (parts.length < 3 || !BridgeKey.isHash(parts[0])) {
                continue;
            }
            try {
                entries.add(new Pending(parts[0], BridgeKey.idOfHash(parts[0]),
                        parts.length == 4 ? cleanName(parts[3]) : "", Instant.parse(parts[2])));
            } catch (RuntimeException broken) {
                // An unreadable line is skipped; the live server rewrites the file anyway.
            }
        }
        return entries;
    }
}
