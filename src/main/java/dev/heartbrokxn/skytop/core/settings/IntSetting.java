package dev.heartbrokxn.skytop.core.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public final class IntSetting extends Setting<Integer> {

    private final int min;
    private final int max;
    private final int step;
    private final String unit;

    public IntSetting(String key, String label, String description, int defaultValue,
                      int min, int max, int step, String unit) {
        super(key, label, description, Math.max(min, Math.min(max, defaultValue)));
        if (min > max || step <= 0) {
            throw new IllegalArgumentException("invalid range for setting " + key);
        }
        this.min = min;
        this.max = max;
        this.step = step;
        this.unit = unit == null ? "" : unit;
    }

    public IntSetting(String key, String label, String description, int defaultValue, int min, int max) {
        this(key, label, description, defaultValue, min, max, 1, "");
    }

    public int min() {
        return min;
    }

    public int max() {
        return max;
    }

    public int step() {
        return step;
    }

    public String unit() {
        return unit;
    }

    @Override
    public Kind kind() {
        return Kind.INT;
    }

    @Override
    protected Integer sanitize(Integer candidate) {
        if (candidate == null) {
            return defaultValue();
        }
        return Math.max(min, Math.min(max, candidate));
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(get());
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            double d = element.getAsDouble();
            if (!Double.isNaN(d) && !Double.isInfinite(d)) {
                setQuietly(dev.heartbrokxn.skytop.core.util.Text.toIntSaturated(d));
                return;
            }
        }
        setQuietly(defaultValue());
    }

    public int value() {
        return get();
    }
}
