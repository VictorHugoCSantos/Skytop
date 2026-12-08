package dev.heartbrokxn.skytop.core.items;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import dev.heartbrokxn.skytop.core.util.Text;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reads the public {@code /v2/resources/skyblock/items} response. The array is read item by item (the full
 * response is about 4 MB), every item is checked on its own, and a response that does not look like the real
 * list (not successful, or far too few items) is rejected so it can never replace good cached data.
 * Fields used: {@code id, name, material, tier, category, description, obtainment, npc_sell_price, skin, stats}.
 */
public final class ItemCatalogParser {

    public static final Pattern ID_PATTERN = Pattern.compile("[A-Z0-9_:;.\\-]{1,100}");
    public static final int DEFAULT_MIN_ITEMS = 100;
    static final int MAX_ITEMS = 30_000;
    private static final int MAX_STATS = 24;
    private static final Pattern MATERIAL = Pattern.compile("[A-Z0-9_]{1,64}");

    private ItemCatalogParser() {}

    public static ItemCatalog parse(String json) {
        return parse(json, DEFAULT_MIN_ITEMS);
    }

    /** @throws IllegalArgumentException when the text is not a usable item list */
    public static ItemCatalog parse(String json, int minItems) {
        if (json == null || json.isBlank()) {
            throw new IllegalArgumentException("empty response");
        }
        boolean success = false;
        long updated = 0;
        List<ItemEntry> unique = new ArrayList<>();
        List<String> duplicates = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int invalid = 0;
        boolean sawItems = false;
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            reader.beginObject();
            while (reader.hasNext()) {
                String key = reader.nextName();
                if ("success".equals(key) && reader.peek() == JsonToken.BOOLEAN) {
                    success = reader.nextBoolean();
                } else if ("lastUpdated".equals(key) && reader.peek() == JsonToken.NUMBER) {
                    updated = reader.nextLong();
                } else if ("items".equals(key) && reader.peek() == JsonToken.BEGIN_ARRAY) {
                    sawItems = true;
                    reader.beginArray();
                    while (reader.hasNext()) {
                        JsonElement el = JsonParser.parseReader(reader);
                        ItemEntry entry = readItem(el);
                        if (entry == null) {
                            invalid++;
                        } else if (!seen.add(entry.id())) {
                            duplicates.add(entry.id());
                        } else {
                            unique.add(entry);
                        }
                        if (unique.size() > MAX_ITEMS) {
                            throw new IllegalArgumentException("too many items");
                        }
                    }
                    reader.endArray();
                } else {
                    reader.skipValue();
                }
            }
            reader.endObject();
        } catch (IOException | RuntimeException e) {
            if (e instanceof IllegalArgumentException iae) {
                throw iae;
            }
            throw new IllegalArgumentException("malformed response", e);
        }
        if (!success || !sawItems) {
            throw new IllegalArgumentException("response was not successful");
        }
        if (unique.size() < minItems) {
            throw new IllegalArgumentException("item list is too small (" + unique.size() + ")");
        }
        return new ItemCatalog(unique, duplicates, invalid, updated);
    }

    private static ItemEntry readItem(JsonElement el) {
        try {
            if (!el.isJsonObject()) {
                return null;
            }
            JsonObject o = el.getAsJsonObject();
            String id = str(o, "id").strip().toUpperCase(Locale.ROOT);
            if (!ID_PATTERN.matcher(id).matches()) {
                return null;
            }
            String name = Text.stripFormatting(str(o, "name")).strip();
            if (name.isEmpty()) {
                name = Text.titleFromId(id);
            }
            if (name.length() > 120) {
                name = name.substring(0, 120);
            }
            String material = str(o, "material").strip().toUpperCase(Locale.ROOT);
            if (!MATERIAL.matcher(material).matches()) {
                material = "";
            }
            String description = clip(Text.stripFormatting(str(o, "description")), 600);
            String obtainment = clip(Text.stripFormatting(str(o, "obtainment")), 200);
            String category = str(o, "category").strip().toUpperCase(Locale.ROOT);
            if (!category.matches("[A-Z0-9_]{0,40}")) {
                category = "";
            }
            double npc = -1;
            if (o.has("npc_sell_price") && o.get("npc_sell_price").isJsonPrimitive()) {
                double d = o.get("npc_sell_price").getAsDouble();
                npc = Double.isNaN(d) || Double.isInfinite(d) || d < 0 ? -1 : d;
            }
            boolean skin = o.has("skin") && o.get("skin").isJsonObject();
            return new ItemEntry(id, name, material, Rarity.parse(str(o, "tier")), category, description, obtainment,
                    npc, skin, readStats(o));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Map<String, Double> readStats(JsonObject o) {
        Map<String, Double> stats = new LinkedHashMap<>();
        if (!o.has("stats") || !o.get("stats").isJsonObject()) {
            return Map.of();
        }
        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("stats").entrySet()) {
            if (stats.size() >= MAX_STATS) {
                break;
            }
            try {
                double d = e.getValue().getAsDouble();
                if (!Double.isNaN(d) && !Double.isInfinite(d) && e.getKey().length() <= 40) {
                    // the source mixes DAMAGE and damage; one entry per stat, upper-case value wins on conflicts
                    stats.merge(e.getKey().toLowerCase(Locale.ROOT), d, Math::max);
                }
            } catch (RuntimeException ignored) {
                // skip non-numeric stat
            }
        }
        return Map.copyOf(stats);
    }

    private static String str(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonPrimitive()) {
            return "";
        }
        return o.get(key).getAsString();
    }

    private static String clip(String s, int max) {
        String t = s.strip();
        return t.length() <= max ? t : t.substring(0, max - 1) + "…";
    }
}
