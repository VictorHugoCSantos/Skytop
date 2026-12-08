package dev.heartbrokxn.skytop.core.diana;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Counters of one hunt (a session or the all-time total). */
public final class DianaStats {

    private static final int MAX_DROP_KINDS = 200;

    private long burrows;
    private long chains;
    private long coins;
    private final EnumMap<DianaCreature, Long> mobs = new EnumMap<>(DianaCreature.class);
    /** Creatures dug since the last one of each kind (reset to 0 when that kind spawns). */
    private final EnumMap<DianaCreature, Long> since = new EnumMap<>(DianaCreature.class);
    private final Map<String, Long> drops = new LinkedHashMap<>();
    /** Creatures whose name was not in the table (kept visible instead of dropped). */
    private long unknownMobs;

    public long burrows() { return burrows; }

    public long chains() { return chains; }

    public long coins() { return coins; }

    public long unknownMobs() { return unknownMobs; }

    public long mobs(DianaCreature c) { return mobs.getOrDefault(c, 0L); }

    public long since(DianaCreature c) { return since.getOrDefault(c, 0L); }

    public long totalMobs() {
        long n = unknownMobs;
        for (long v : mobs.values()) {
            n += v;
        }
        return n;
    }

    public Map<String, Long> drops() { return Map.copyOf(drops); }

    public long drop(String name) { return drops.getOrDefault(name, 0L); }

    void burrowDug(boolean finished) {
        burrows++;
        if (finished) {
            chains++;
        }
    }

    /** @return how many creatures were dug since the previous one of this kind, before it was reset */
    long creatureDug(DianaCreature c) {
        if (c == null) {
            unknownMobs++;
            return 0;
        }
        long before = since(c);
        mobs.merge(c, 1L, Long::sum);
        for (DianaCreature other : DianaCreature.values()) {
            since.put(other, other == c ? 0L : since(other) + 1);
        }
        return before;
    }

    void addCoins(long amount) {
        coins = Math.min(Long.MAX_VALUE / 2, coins + Math.max(0, amount));
    }

    void addDrop(String name) {
        if (drops.containsKey(name) || drops.size() < MAX_DROP_KINDS) {
            drops.merge(name, 1L, Long::sum);
        }
    }

    public void reset() {
        burrows = 0;
        chains = 0;
        coins = 0;
        unknownMobs = 0;
        mobs.clear();
        since.clear();
        drops.clear();
    }

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("burrows", burrows);
        o.addProperty("chains", chains);
        o.addProperty("coins", coins);
        o.addProperty("unknownMobs", unknownMobs);
        JsonObject m = new JsonObject();
        mobs.forEach((k, v) -> m.addProperty(k.name(), v));
        o.add("mobs", m);
        JsonObject s = new JsonObject();
        since.forEach((k, v) -> s.addProperty(k.name(), v));
        o.add("since", s);
        JsonObject d = new JsonObject();
        drops.forEach(d::addProperty);
        o.add("drops", d);
        return o;
    }

    /** Loads saved counters; unknown or invalid entries are skipped. */
    public void fromJson(JsonElement element) {
        reset();
        if (element == null || !element.isJsonObject()) {
            return;
        }
        JsonObject o = element.getAsJsonObject();
        burrows = num(o, "burrows");
        chains = num(o, "chains");
        coins = num(o, "coins");
        unknownMobs = num(o, "unknownMobs");
        creatures(o, "mobs", mobs);
        creatures(o, "since", since);
        if (o.has("drops") && o.get("drops").isJsonObject()) {
            for (var e : o.getAsJsonObject("drops").entrySet()) {
                long v = value(e.getValue());
                if (v > 0 && e.getKey().length() <= 60 && drops.size() < MAX_DROP_KINDS) {
                    drops.put(e.getKey(), v);
                }
            }
        }
    }

    private static void creatures(JsonObject o, String key, EnumMap<DianaCreature, Long> into) {
        if (!o.has(key) || !o.get(key).isJsonObject()) {
            return;
        }
        for (var e : o.getAsJsonObject(key).entrySet()) {
            try {
                long v = value(e.getValue());
                if (v >= 0) {
                    into.put(DianaCreature.valueOf(e.getKey()), v);
                }
            } catch (IllegalArgumentException ignored) {
                // creature no longer known
            }
        }
    }

    private static long num(JsonObject o, String k) {
        return o.has(k) ? Math.max(0, value(o.get(k))) : 0;
    }

    private static long value(JsonElement e) {
        try {
            return e.isJsonPrimitive() ? e.getAsLong() : 0;
        } catch (RuntimeException ex) {
            return 0;
        }
    }
}
