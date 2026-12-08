package dev.heartbrokxn.skytop.core.shortcut;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.heartbrokxn.skytop.core.log.Log;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

/**
 * User-defined keyboard shortcuts. One key press runs exactly one command that the user typed
 * themselves. There is no chaining, no delays, no repetition and no conditions, so a shortcut is
 * only a convenience for what the player could type, not an automation. A short cooldown keeps a
 * held key from flooding the server.
 */
public final class ShortcutManager {

    public static final int MAX_SHORTCUTS = 32;
    public static final int MAX_COMMAND_LENGTH = 200;
    public static final long COOLDOWN_MS = 1_000;
    private static final Pattern LABEL = Pattern.compile("[\\p{L}\\p{N} _.-]{1,24}");

    public record Shortcut(String label, String command, int keyCode) {}

    private final List<Shortcut> shortcuts = new ArrayList<>();
    private final Map<Integer, Long> lastFired = new HashMap<>();
    private final LongSupplier clock;
    private Runnable changeListener = () -> { };

    public ShortcutManager(LongSupplier clock) {
        this.clock = clock;
    }

    public void setChangeListener(Runnable listener) {
        this.changeListener = listener == null ? () -> { } : listener;
    }

    public List<Shortcut> all() {
        return List.copyOf(shortcuts);
    }

    /**
     * Cleans up a command: removes the leading slash and surrounding space. Returns {@code null} when
     * the text is empty, too long, contains control characters, or is a chat message instead of a command.
     */
    public static String normalizeCommand(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.strip();
        while (s.startsWith("/")) {
            s = s.substring(1).stripLeading();
        }
        if (s.isEmpty() || s.length() > MAX_COMMAND_LENGTH) {
            return null;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isISOControl(c) || c == '§') {
                return null;
            }
        }
        return s;
    }

    /** Adds a shortcut; returns an error message or {@code null} on success. */
    public String add(String label, String command, int keyCode) {
        if (label == null || !LABEL.matcher(label.strip()).matches()) {
            return "The name must be 1-24 letters, digits, spaces, '.', '_' or '-'.";
        }
        String cmd = normalizeCommand(command);
        if (cmd == null) {
            return "The command is empty, too long, or has invalid characters.";
        }
        if (keyCode <= 0) {
            return "Pick a key first.";
        }
        if (shortcuts.size() >= MAX_SHORTCUTS) {
            return "Too many shortcuts (maximum " + MAX_SHORTCUTS + ").";
        }
        String clean = label.strip();
        for (Shortcut s : shortcuts) {
            if (s.label().equalsIgnoreCase(clean)) {
                return "A shortcut named '" + clean + "' already exists.";
            }
            if (s.keyCode() == keyCode) {
                return "That key is already used by '" + s.label() + "'.";
            }
        }
        shortcuts.add(new Shortcut(clean, cmd, keyCode));
        changeListener.run();
        return null;
    }

    public boolean remove(String label) {
        boolean removed = shortcuts.removeIf(s -> s.label().equalsIgnoreCase(label == null ? "" : label.strip()));
        if (removed) {
            changeListener.run();
        }
        return removed;
    }

    public Optional<Shortcut> forKey(int keyCode) {
        for (Shortcut s : shortcuts) {
            if (s.keyCode() == keyCode) {
                return Optional.of(s);
            }
        }
        return Optional.empty();
    }

    /**
     * Returns the command to run for this key press, or empty when there is no shortcut or it is on cooldown.
     * Only call this for a real key press event, never for a held key.
     */
    public Optional<String> onKeyPress(int keyCode) {
        Optional<Shortcut> found = forKey(keyCode);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        long now = clock.getAsLong();
        Long last = lastFired.get(keyCode);
        if (last != null && now - last < COOLDOWN_MS) {
            return Optional.empty();
        }
        lastFired.put(keyCode, now);
        return Optional.of(found.get().command());
    }

    public void clear() {
        shortcuts.clear();
        lastFired.clear();
        changeListener.run();
    }

    public JsonArray toJson() {
        JsonArray array = new JsonArray();
        for (Shortcut s : shortcuts) {
            JsonObject o = new JsonObject();
            o.addProperty("label", s.label());
            o.addProperty("command", s.command());
            o.addProperty("key", s.keyCode());
            array.add(o);
        }
        return array;
    }

    public void fromJson(JsonElement element) {
        shortcuts.clear();
        lastFired.clear();
        if (element == null || !element.isJsonArray()) {
            return;
        }
        for (JsonElement e : element.getAsJsonArray()) {
            if (!e.isJsonObject()) {
                continue;
            }
            JsonObject o = e.getAsJsonObject();
            try {
                String label = o.get("label").getAsString();
                String command = o.get("command").getAsString();
                int key = o.get("key").getAsInt();
                String error = addQuietly(label, command, key);
                if (error != null) {
                    Log.warn("Ignoring invalid shortcut entry: " + error);
                }
            } catch (RuntimeException ex) {
                Log.warn("Ignoring malformed shortcut entry");
            }
        }
    }

    private String addQuietly(String label, String command, int keyCode) {
        Runnable saved = changeListener;
        changeListener = () -> { };
        try {
            return add(label, command, keyCode);
        } finally {
            changeListener = saved;
        }
    }

    /** Human-readable name of a GLFW key code for the few keys that have no printable name. */
    public static String keyLabel(int keyCode) {
        return String.format(Locale.ROOT, "key %d", keyCode);
    }
}
