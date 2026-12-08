package dev.heartbrokxn.skytop.core.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.Locale;

/** An ARGB color, stored in JSON as {@code "#RRGGBB"} or {@code "#AARRGGBB"}. */
public final class ColorSetting extends Setting<Integer> {

    public ColorSetting(String key, String label, String description, int defaultArgb) {
        super(key, label, description, defaultArgb);
    }

    @Override
    public Kind kind() {
        return Kind.COLOR;
    }

    @Override
    protected Integer sanitize(Integer candidate) {
        return candidate == null ? defaultValue() : candidate;
    }

    /** {@code "#FFAA00"} or {@code "#CCFFAA00"} -> ARGB, or {@code null} when invalid. */
    public static Integer parse(String text) {
        if (text == null) {
            return null;
        }
        String s = text.strip();
        if (s.startsWith("#")) {
            s = s.substring(1);
        }
        if (s.length() != 6 && s.length() != 8) {
            return null;
        }
        for (int i = 0; i < s.length(); i++) {
            if (Character.digit(s.charAt(i), 16) < 0) {
                return null;
            }
        }
        long v = Long.parseLong(s, 16);
        if (s.length() == 6) {
            v |= 0xFF000000L;
        }
        return (int) v;
    }

    public static String format(int argb) {
        return String.format(Locale.ROOT, "#%08X", argb);
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(format(get()));
    }

    @Override
    public void fromJson(JsonElement element) {
        Integer parsed = null;
        if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            parsed = parse(element.getAsString());
        }
        setQuietly(parsed == null ? defaultValue() : parsed);
    }
}
