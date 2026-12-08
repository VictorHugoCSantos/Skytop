package dev.heartbrokxn.skytop.core.profile;

import dev.heartbrokxn.skytop.core.log.Redactor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Holds the user's own Hypixel API key in a separate file, outside config.json and its backups, so it is
 * never exported with a settings backup. The key is only ever sent to api.hypixel.net as a request header.
 */
public final class ApiKeyStore {

    static final String FILE_NAME = "hypixel-api-key.txt";
    private static final Pattern FORMAT = Pattern.compile("[A-Za-z0-9-]{16,64}");

    private final Path file;
    private volatile String key;

    public ApiKeyStore(Path configDir) {
        this.file = configDir.resolve(FILE_NAME);
        try {
            if (Files.isRegularFile(file) && Files.size(file) < 256) {
                String text = Files.readString(file, StandardCharsets.UTF_8).trim();
                if (FORMAT.matcher(text).matches()) {
                    key = text;
                    Redactor.registerSecret(text);
                }
            }
        } catch (IOException | RuntimeException ignored) {
            key = null;
        }
    }

    public static boolean isValidFormat(String candidate) {
        return candidate != null && FORMAT.matcher(candidate.trim()).matches();
    }

    public boolean present() {
        return key != null;
    }

    public Optional<String> get() {
        return Optional.ofNullable(key);
    }

    /** Last four characters only, for display. */
    public String masked() {
        String k = key;
        return k == null ? "" : "••••••••" + k.substring(k.length() - 4);
    }

    /** Saves a key; returns false for an invalid format or when the file cannot be written. */
    public synchronized boolean set(String candidate) {
        if (!isValidFormat(candidate)) {
            return false;
        }
        String clean = candidate.trim();
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, clean, StandardCharsets.UTF_8);
            try {
                Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
            } catch (UnsupportedOperationException | IOException ignored) {
                // not a POSIX file system (Windows): the profile folder's own permissions apply
            }
        } catch (IOException e) {
            return false;
        }
        String old = key;
        key = clean;
        Redactor.forgetSecret(old);
        Redactor.registerSecret(clean);
        return true;
    }

    public synchronized void clear() {
        Redactor.forgetSecret(key);
        key = null;
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
            // nothing else can be done; the in-memory copy is already gone
        }
    }
}
