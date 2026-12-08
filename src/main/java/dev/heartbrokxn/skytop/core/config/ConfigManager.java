package dev.heartbrokxn.skytop.core.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.heartbrokxn.skytop.core.log.Log;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Reads and writes the single Skytop configuration file.
 *
 * <ul>
 *   <li>Writes are atomic (temp file + rename), so a crash never leaves a half-written file.</li>
 *   <li>Every save first keeps a timestamped backup of the previous file (the newest {@value #MAX_BACKUPS} are kept).</li>
 *   <li>A corrupt file is moved aside, never deleted, and the latest valid backup is used instead.</li>
 *   <li>The file contains settings only. No credentials, tokens or account data ever go in it.</li>
 * </ul>
 */
public final class ConfigManager {

    public static final int SCHEMA_VERSION = 2;
    public static final int MAX_BACKUPS = 10;
    public static final long MAX_FILE_BYTES = 2L * 1024 * 1024;

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path file;
    private final Path backupDir;

    public ConfigManager(Path configDir) {
        this.file = configDir.resolve("skytop.json");
        this.backupDir = configDir.resolve("backups");
    }

    public Path file() {
        return file;
    }

    public Path backupDir() {
        return backupDir;
    }

    /** Result of {@link #load()}. */
    public record LoadResult(JsonObject data, Source source, String note) {
        public enum Source { FILE, BACKUP, DEFAULTS }
    }

    public LoadResult load() {
        if (!Files.exists(file)) {
            return new LoadResult(new JsonObject(), LoadResult.Source.DEFAULTS, "No configuration file yet.");
        }
        Optional<JsonObject> main = tryParse(file);
        if (main.isPresent()) {
            return new LoadResult(upgraded(main.get()), LoadResult.Source.FILE, noteFor(main.get()));
        }
        Path aside = moveCorruptAside();
        for (Path backup : listBackups()) {
            Optional<JsonObject> parsed = tryParse(backup);
            if (parsed.isPresent()) {
                Log.warn("Configuration was unreadable; restored from backup " + backup.getFileName());
                return new LoadResult(upgraded(parsed.get()), LoadResult.Source.BACKUP,
                        "The configuration file was corrupt. Restored from " + backup.getFileName()
                                + (aside == null ? "" : " (damaged file kept as " + aside.getFileName() + ")."));
            }
        }
        return new LoadResult(new JsonObject(), LoadResult.Source.DEFAULTS,
                "The configuration file was corrupt and no valid backup exists. Defaults are in use"
                        + (aside == null ? "." : " (damaged file kept as " + aside.getFileName() + ")."));
    }

    private static JsonObject upgraded(JsonObject root) {
        return ConfigMigrations.migrate(root, SCHEMA_VERSION);
    }

    private static String noteFor(JsonObject root) {
        // versions above the supported one are left untouched by upgraded(), so this still sees them
        return ConfigMigrations.versionOf(root) > SCHEMA_VERSION
                ? "The configuration was written by a newer Skytop. Unknown settings are kept." : "";
    }

    /** True when a settings file or any backup exists, i.e. Skytop has been used on this computer before. */
    public boolean hasAnyState() {
        return Files.exists(file) || !listBackups().isEmpty();
    }

    private Optional<JsonObject> tryParse(Path path) {
        try {
            if (Files.size(path) > MAX_FILE_BYTES) {
                return Optional.empty();
            }
            String text = Files.readString(path, StandardCharsets.UTF_8);
            JsonElement parsed = JsonParser.parseString(text);
            if (!parsed.isJsonObject()) {
                return Optional.empty();
            }
            return Optional.of(parsed.getAsJsonObject());
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    private Path moveCorruptAside() {
        try {
            Path target = file.resolveSibling("skytop.json.corrupt-" + LocalDateTime.now().format(STAMP));
            Files.move(file, target, StandardCopyOption.REPLACE_EXISTING);
            return target;
        } catch (IOException e) {
            Log.warn("Could not move the corrupt configuration aside", e);
            return null;
        }
    }

    /** Saves {@code data} atomically, after backing up the current file. */
    public void save(JsonObject data) throws IOException {
        Files.createDirectories(file.getParent());
        JsonObject root = new JsonObject();
        root.addProperty("schema", SCHEMA_VERSION);
        for (String key : data.keySet()) {
            root.add(key, data.get(key));
        }
        backupCurrent();
        Path tmp = file.resolveSibling("skytop.json.tmp");
        Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
        try {
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void backupCurrent() {
        if (!Files.exists(file)) {
            return;
        }
        try {
            Files.createDirectories(backupDir);
            Path target = backupDir.resolve("skytop-" + LocalDateTime.now().format(STAMP) + ".json");
            Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
            pruneBackups();
        } catch (IOException e) {
            Log.warn("Could not create a configuration backup", e);
        }
    }

    private void pruneBackups() {
        List<Path> all = listBackups();
        for (int i = MAX_BACKUPS; i < all.size(); i++) {
            try {
                Files.deleteIfExists(all.get(i));
            } catch (IOException ignored) {
                // Best effort.
            }
        }
    }

    /** Backups, newest first. */
    public List<Path> listBackups() {
        if (!Files.isDirectory(backupDir)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(backupDir)) {
            List<Path> list = new ArrayList<>(s.filter(p -> p.getFileName().toString().startsWith("skytop-")
                    && p.getFileName().toString().endsWith(".json")).toList());
            list.sort(Collections.reverseOrder());
            return list;
        } catch (IOException e) {
            return List.of();
        }
    }

    /**
     * Resets to defaults: the current file is kept as a backup first, then removed.
     * Returns the backup that was written, if any.
     */
    public Optional<Path> reset() throws IOException {
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        Files.createDirectories(backupDir);
        Path target = backupDir.resolve("skytop-" + LocalDateTime.now().format(STAMP) + "-before-reset.json");
        Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
        Files.delete(file);
        return Optional.of(target);
    }

    /** Loads a specific backup by file name (only names inside the backup folder are accepted). */
    public Optional<JsonObject> readBackup(String fileName) {
        if (fileName == null || fileName.contains("/") || fileName.contains("\\") || fileName.contains("..")) {
            return Optional.empty();
        }
        Path p = backupDir.resolve(fileName).normalize();
        if (!p.startsWith(backupDir.normalize()) || !Files.isRegularFile(p)) {
            return Optional.empty();
        }
        return tryParse(p);
    }
}
