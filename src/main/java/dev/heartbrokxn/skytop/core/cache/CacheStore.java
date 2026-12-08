package dev.heartbrokxn.skytop.core.cache;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.heartbrokxn.skytop.core.log.Log;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Persistent cache for downloaded data, kept in its own folder (normally {@code config/skytop/cache}) and
 * separate from the user's settings. Every entry is a data file plus a small metadata file holding the
 * save time and a SHA-256 of the data, so damaged files are detected and ignored instead of being trusted.
 * Callers only store data they have already validated, so what is on disk is always the last known good copy.
 */
public final class CacheStore {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.-]{0,63}");

    /** A cache entry that passed the integrity check. */
    public record Entry(String name, byte[] data, long savedAt, String source) {
        public String text() {
            return new String(data, StandardCharsets.UTF_8);
        }
    }

    /** Summary of one entry for status commands. */
    public record Info(String name, long bytes, long savedAt) {}

    private final Path dir;
    private final LongSupplier clock;

    public CacheStore(Path dir, LongSupplier clock) {
        this.dir = dir;
        this.clock = clock;
    }

    public Path directory() {
        return dir;
    }

    private Path dataFile(String name) {
        return dir.resolve(name + ".dat");
    }

    private Path metaFile(String name) {
        return dir.resolve(name + ".meta.json");
    }

    private static void checkName(String name) {
        if (name == null || !NAME.matcher(name).matches() || name.contains("..")) {
            throw new IllegalArgumentException("Invalid cache name");
        }
    }

    /** Reads an entry. Returns empty if it does not exist or fails the integrity check (it is then moved aside). */
    public Optional<Entry> read(String name) {
        checkName(name);
        Path data = dataFile(name);
        Path meta = metaFile(name);
        if (!Files.isRegularFile(data) || !Files.isRegularFile(meta)) {
            return Optional.empty();
        }
        try {
            JsonObject m = JsonParser.parseString(Files.readString(meta, StandardCharsets.UTF_8)).getAsJsonObject();
            byte[] bytes = Files.readAllBytes(data);
            String expected = m.get("sha256").getAsString();
            if (!sha256(bytes).equalsIgnoreCase(expected) || m.get("size").getAsLong() != bytes.length) {
                quarantine(name);
                return Optional.empty();
            }
            return Optional.of(new Entry(name, bytes, m.get("savedAt").getAsLong(),
                    m.has("source") ? m.get("source").getAsString() : ""));
        } catch (IOException | RuntimeException e) {
            quarantine(name);
            return Optional.empty();
        }
    }

    /** Stores validated data atomically. The previous good copy stays untouched if anything fails. */
    public void write(String name, byte[] data, String source) throws IOException {
        checkName(name);
        Files.createDirectories(dir);
        JsonObject m = new JsonObject();
        m.addProperty("savedAt", clock.getAsLong());
        m.addProperty("size", data.length);
        m.addProperty("sha256", sha256(data));
        m.addProperty("source", source == null ? "" : source);
        Path dataTmp = dir.resolve(name + ".dat.tmp");
        Path metaTmp = dir.resolve(name + ".meta.tmp");
        Files.write(dataTmp, data);
        Files.writeString(metaTmp, m.toString(), StandardCharsets.UTF_8);
        move(dataTmp, dataFile(name));
        move(metaTmp, metaFile(name));
    }

    private static void move(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public boolean isFresh(Entry entry, long ttlMillis) {
        long age = clock.getAsLong() - entry.savedAt();
        return age >= 0 && age < ttlMillis;
    }

    public void delete(String name) {
        checkName(name);
        try {
            Files.deleteIfExists(dataFile(name));
            Files.deleteIfExists(metaFile(name));
        } catch (IOException e) {
            Log.warn("Could not delete cache entry " + name, e);
        }
    }

    /** Removes every entry. Settings are never touched because they live outside this folder. */
    public int clear() {
        int removed = 0;
        for (Info i : list()) {
            delete(i.name());
            removed++;
        }
        return removed;
    }

    public List<Info> list() {
        List<Info> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) {
            return out;
        }
        try (Stream<Path> files = Files.list(dir)) {
            files.filter(p -> p.getFileName().toString().endsWith(".dat")).forEach(p -> {
                String file = p.getFileName().toString();
                String name = file.substring(0, file.length() - 4);
                if (!NAME.matcher(name).matches()) {
                    return;
                }
                read(name).ifPresent(e -> out.add(new Info(name, e.data().length, e.savedAt())));
            });
        } catch (IOException e) {
            Log.warn("Could not list the cache", e);
        }
        out.sort((a, b) -> a.name().compareTo(b.name()));
        return out;
    }

    private void quarantine(String name) {
        Log.warn("Cache entry '" + name + "' failed its integrity check and was discarded.");
        delete(name);
    }

    static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
