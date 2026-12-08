package dev.heartbrokxn.skytop.core.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.List;

/** One value out of a fixed list. */
public final class ChoiceSetting extends Setting<String> {

    private final List<String> choices;

    public ChoiceSetting(String key, String label, String description, String defaultValue, List<String> choices) {
        super(key, label, description, defaultValue);
        if (choices == null || choices.isEmpty() || !choices.contains(defaultValue)) {
            throw new IllegalArgumentException("default must be one of the choices for " + key);
        }
        this.choices = List.copyOf(choices);
    }

    public List<String> choices() {
        return choices;
    }

    @Override
    public Kind kind() {
        return Kind.CHOICE;
    }

    @Override
    protected String sanitize(String candidate) {
        return candidate != null && choices.contains(candidate) ? candidate : defaultValue();
    }

    public void cycle(int direction) {
        int idx = choices.indexOf(get());
        int next = Math.floorMod(idx + direction, choices.size());
        set(choices.get(next));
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
