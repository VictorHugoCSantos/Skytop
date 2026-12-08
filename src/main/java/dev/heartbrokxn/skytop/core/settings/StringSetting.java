package dev.heartbrokxn.skytop.core.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.function.Predicate;

public final class StringSetting extends Setting<String> {

    private final int maxLength;
    private final Predicate<String> validator;

    public StringSetting(String key, String label, String description, String defaultValue,
                         int maxLength, Predicate<String> validator) {
        super(key, label, description, defaultValue);
        this.maxLength = maxLength;
        this.validator = validator == null ? s -> true : validator;
    }

    public StringSetting(String key, String label, String description, String defaultValue, int maxLength) {
        this(key, label, description, defaultValue, maxLength, null);
    }

    public int maxLength() {
        return maxLength;
    }

    @Override
    public Kind kind() {
        return Kind.STRING;
    }

    @Override
    protected String sanitize(String candidate) {
        if (candidate == null) {
            return defaultValue();
        }
        String s = candidate.strip();
        if (s.length() > maxLength) {
            s = s.substring(0, maxLength);
        }
        for (int i = 0; i < s.length(); i++) {
            if (Character.isISOControl(s.charAt(i))) {
                return defaultValue();
            }
        }
        return validator.test(s) ? s : defaultValue();
    }

    /** True when {@code candidate} would be accepted as-is. Lets the UI show an error instead of silently reverting. */
    public boolean accepts(String candidate) {
        return candidate != null && sanitize(candidate).equals(candidate.strip())
                && (candidate.strip().equals(defaultValue()) || validator.test(candidate.strip()));
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(get());
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            setQuietly(element.getAsString());
        } else {
            setQuietly(defaultValue());
        }
    }
}
