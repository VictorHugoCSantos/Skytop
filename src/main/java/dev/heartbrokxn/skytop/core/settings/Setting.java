package dev.heartbrokxn.skytop.core.settings;

import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * A single user-configurable value. Every setting validates its own input, so a corrupted or
 * hand-edited configuration can never put a module into an invalid state.
 */
public abstract class Setting<T> {

    public enum Kind { BOOLEAN, INT, STRING, CHOICE, COLOR, STRING_LIST }

    private final String key;
    private final String label;
    private final String description;
    private final T defaultValue;
    private T value;
    private final List<Consumer<T>> listeners = new ArrayList<>();

    protected Setting(String key, String label, String description, T defaultValue) {
        this.key = Objects.requireNonNull(key);
        this.label = Objects.requireNonNull(label);
        this.description = description == null ? "" : description;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    public final String key() {
        return key;
    }

    public final String label() {
        return label;
    }

    public final String description() {
        return description;
    }

    public final T defaultValue() {
        return defaultValue;
    }

    public final T get() {
        return value;
    }

    public abstract Kind kind();

    /** Returns a valid value derived from {@code candidate}, or the default when it cannot be repaired. */
    protected abstract T sanitize(T candidate);

    public abstract JsonElement toJson();

    /** Reads a value from JSON. Anything invalid falls back to the default. */
    public abstract void fromJson(JsonElement element);

    public final void set(T newValue) {
        T clean = sanitize(newValue);
        if (Objects.equals(clean, value)) {
            return;
        }
        value = clean;
        for (Consumer<T> listener : List.copyOf(listeners)) {
            listener.accept(clean);
        }
    }

    /** Sets the value without notifying listeners. Used while loading configuration. */
    protected final void setQuietly(T newValue) {
        value = sanitize(newValue);
    }

    public final void reset() {
        set(defaultValue);
    }

    public final boolean isDefault() {
        return Objects.equals(value, defaultValue);
    }

    public final void onChange(Consumer<T> listener) {
        listeners.add(listener);
    }
}
