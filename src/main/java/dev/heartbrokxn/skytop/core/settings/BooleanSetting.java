package dev.heartbrokxn.skytop.core.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public final class BooleanSetting extends Setting<Boolean> {

    public BooleanSetting(String key, String label, String description, boolean defaultValue) {
        super(key, label, description, defaultValue);
    }

    @Override
    public Kind kind() {
        return Kind.BOOLEAN;
    }

    @Override
    protected Boolean sanitize(Boolean candidate) {
        return candidate == null ? defaultValue() : candidate;
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(get());
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()) {
            setQuietly(element.getAsBoolean());
        } else {
            setQuietly(defaultValue());
        }
    }

    public boolean on() {
        return get();
    }

    public void toggle() {
        set(!get());
    }
}
