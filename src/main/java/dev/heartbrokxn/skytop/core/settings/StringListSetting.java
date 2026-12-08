package dev.heartbrokxn.skytop.core.settings;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.function.Predicate;

/** An ordered list of unique, validated strings (tracked items, keywords, ...). */
public final class StringListSetting extends Setting<List<String>> {

    private final int maxItems;
    private final int maxItemLength;
    private final Predicate<String> validator;
    private final UnaryOperator<String> normalizer;

    public StringListSetting(String key, String label, String description, int maxItems, int maxItemLength,
                             UnaryOperator<String> normalizer, Predicate<String> validator) {
        super(key, label, description, List.of());
        this.maxItems = maxItems;
        this.maxItemLength = maxItemLength;
        this.normalizer = normalizer == null ? UnaryOperator.identity() : normalizer;
        this.validator = validator == null ? s -> true : validator;
    }

    public int maxItems() {
        return maxItems;
    }

    public int maxItemLength() {
        return maxItemLength;
    }

    @Override
    public Kind kind() {
        return Kind.STRING_LIST;
    }

    /** Normalizes one entry; returns {@code null} when the entry is not acceptable. */
    public String normalizeEntry(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.strip();
        if (s.isEmpty() || s.length() > maxItemLength) {
            return null;
        }
        for (int i = 0; i < s.length(); i++) {
            if (Character.isISOControl(s.charAt(i))) {
                return null;
            }
        }
        s = normalizer.apply(s);
        return validator.test(s) ? s : null;
    }

    @Override
    protected List<String> sanitize(List<String> candidate) {
        if (candidate == null) {
            return List.of();
        }
        LinkedHashSet<String> clean = new LinkedHashSet<>();
        for (String raw : candidate) {
            String entry = normalizeEntry(raw);
            if (entry != null) {
                clean.add(entry);
            }
            if (clean.size() >= maxItems) {
                break;
            }
        }
        return List.copyOf(clean);
    }

    /** Adds an entry. Returns false when it is invalid, a duplicate, or the list is full. */
    public boolean add(String raw) {
        String entry = normalizeEntry(raw);
        if (entry == null) {
            return false;
        }
        List<String> current = get();
        if (current.contains(entry) || current.size() >= maxItems) {
            return false;
        }
        List<String> next = new ArrayList<>(current);
        next.add(entry);
        set(next);
        return true;
    }

    public boolean remove(String raw) {
        String entry = normalizeEntry(raw);
        if (entry == null || !get().contains(entry)) {
            return false;
        }
        List<String> next = new ArrayList<>(get());
        next.remove(entry);
        set(next);
        return true;
    }

    @Override
    public JsonElement toJson() {
        JsonArray array = new JsonArray();
        for (String s : get()) {
            array.add(new JsonPrimitive(s));
        }
        return array;
    }

    @Override
    public void fromJson(JsonElement element) {
        List<String> raw = new ArrayList<>();
        if (element != null && element.isJsonArray()) {
            for (JsonElement e : element.getAsJsonArray()) {
                if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
                    raw.add(e.getAsString());
                }
            }
        }
        setQuietly(raw);
    }
}
