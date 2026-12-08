package dev.heartbrokxn.skytop.core.profile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Dungeons;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Gear;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Item;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Member;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Pet;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Profile;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Profiles;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Slayer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Reads the answer of {@code GET /v2/skyblock/profiles?uuid=...}. Every field is optional: a missing or
 * oddly typed value becomes a neutral default and never throws, because Hypixel hides parts of the data
 * (API settings) and changes the format over time.
 */
public final class ProfileParser {

    private ProfileParser() {}

    public static Profiles parse(String json, String uuid) {
        JsonObject root;
        try {
            root = JsonParser.parseString(json).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Hypixel answer is not JSON");
        }
        if (!bool(root, "success")) {
            String cause = str(root, "cause");
            throw new IllegalArgumentException(cause.isEmpty() ? "Hypixel refused the request" : "Hypixel: " + cause);
        }
        String key = uuid.replace("-", "").toLowerCase(Locale.ROOT);
        List<Profile> out = new ArrayList<>();
        JsonElement arr = root.get("profiles");
        if (arr != null && arr.isJsonArray()) {
            for (JsonElement e : arr.getAsJsonArray()) {
                if (!e.isJsonObject()) {
                    continue;
                }
                JsonObject p = e.getAsJsonObject();
                JsonObject members = obj(p, "members");
                if (!members.has(key)) {
                    continue;
                }
                JsonObject m = obj(members, key);
                JsonObject banking = obj(p, "banking");
                out.add(new Profile(str(p, "profile_id"), str(p, "cute_name"), bool(p, "selected"),
                        str(p, "game_mode").isEmpty() ? "normal" : str(p, "game_mode"),
                        num(banking, "balance"), banking.has("balance"), member(key, m)));
            }
        }
        return new Profiles(key, List.copyOf(out));
    }

    static Member member(String uuid, JsonObject m) {
        JsonObject currencies = obj(m, "currencies");
        JsonObject profile = obj(m, "profile");
        JsonObject playerData = obj(m, "player_data");
        JsonObject experience = obj(playerData, "experience");

        Map<String, Double> skills = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : experience.entrySet()) {
            if (e.getKey().startsWith("SKILL_") && e.getValue().isJsonPrimitive()) {
                skills.put(e.getKey().substring(6), num(experience, e.getKey()));
            }
        }
        Map<String, Long> essence = new TreeMap<>();
        for (Map.Entry<String, JsonElement> e : obj(currencies, "essence").entrySet()) {
            if (e.getValue().isJsonObject()) {
                essence.put(e.getKey().toUpperCase(Locale.ROOT), (long) num(e.getValue().getAsJsonObject(), "current"));
            }
        }
        Map<String, Slayer> slayers = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : obj(obj(m, "slayer"), "slayer_bosses").entrySet()) {
            if (!e.getValue().isJsonObject()) {
                continue;
            }
            JsonObject s = e.getValue().getAsJsonObject();
            Map<Integer, Integer> kills = new TreeMap<>();
            for (Map.Entry<String, JsonElement> k : s.entrySet()) {
                if (k.getKey().startsWith("boss_kills_tier_")) {
                    try {
                        kills.put(Integer.parseInt(k.getKey().substring(16)) + 1, (int) num(s, k.getKey()));
                    } catch (NumberFormatException ignored) {
                        // unknown key shape, skipped
                    }
                }
            }
            slayers.put(e.getKey(), new Slayer(e.getKey(), (long) num(s, "xp"), kills));
        }
        return new Member(uuid,
                num(currencies, "coin_purse"),
                num(profile, "bank_account"),
                bool(profile, "cookie_buff_active"),
                (long) num(obj(m, "leveling"), "experience"),
                profile.has("first_join") ? (long) num(profile, "first_join") : -1L,
                (int) num(obj(m, "fairy_soul"), "total_collected"),
                skills, essence, slayers,
                dungeons(obj(m, "dungeons")),
                pets(arr(obj(m, "pets_data"), "pets")),
                gear(obj(m, "inventory")),
                m.has("currencies"),
                experience.size() > 0);
    }

    private static Dungeons dungeons(JsonObject d) {
        JsonObject types = obj(d, "dungeon_types");
        Map<String, Double> classes = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : obj(d, "player_classes").entrySet()) {
            if (e.getValue().isJsonObject()) {
                classes.put(e.getKey(), num(e.getValue().getAsJsonObject(), "experience"));
            }
        }
        long secrets = (long) num(d, "secrets");
        return new Dungeons(num(obj(types, "catacombs"), "experience"), num(obj(types, "master_catacombs"), "experience"),
                classes, str(d, "selected_dungeon_class"), secrets);
    }

    private static List<Pet> pets(JsonArray arr) {
        List<Pet> out = new ArrayList<>();
        for (JsonElement e : arr) {
            if (!e.isJsonObject()) {
                continue;
            }
            JsonObject p = e.getAsJsonObject();
            String type = str(p, "type");
            if (type.isEmpty()) {
                continue;
            }
            out.add(new Pet(type, str(p, "tier"), num(p, "exp"), str(p, "heldItem"), bool(p, "active"),
                    (int) num(p, "candyUsed")));
        }
        return List.copyOf(out);
    }

    private static Gear gear(JsonObject inventory) {
        if (inventory.size() == 0) {
            return null;
        }
        List<Item> armor = items(inventory.get("inv_armor"));
        List<Item> equipment = items(inventory.get("equipment_contents"));
        JsonObject bags = obj(inventory, "bag_contents");
        List<Item> accessories = items(bags.get("talisman_bag"));
        if (armor == null && equipment == null && accessories == null) {
            return null;
        }
        return new Gear(armor, equipment, accessories);
    }

    /** Decodes one {@code {"type":0,"data":"..."}} blob, or {@code null} when absent or unreadable. */
    static List<Item> items(JsonElement blob) {
        if (blob == null || !blob.isJsonObject() || !blob.getAsJsonObject().has("data")) {
            return null;
        }
        try {
            Map<String, Object> root = Nbt.fromBase64Gzip(blob.getAsJsonObject().get("data").getAsString());
            List<Item> out = new ArrayList<>();
            for (Map<String, Object> slot : Nbt.compounds(root, "i")) {
                if (slot.isEmpty()) {
                    continue;
                }
                Map<String, Object> tag = Nbt.compound(slot, "tag");
                String id = String.valueOf(Nbt.compound(tag, "ExtraAttributes").getOrDefault("id", ""));
                String name = String.valueOf(Nbt.compound(tag, "display").getOrDefault("Name", id));
                int count = slot.get("Count") instanceof Number n ? n.intValue() : 1;
                out.add(new Item(id, stripColors(name), count));
            }
            return List.copyOf(out);
        } catch (java.io.IOException | RuntimeException e) {
            return null;
        }
    }

    static String stripColors(String s) {
        return s.replaceAll("§.", "");
    }

    // ---- tolerant JSON accessors -------------------------------------------------------------------

    private static JsonObject obj(JsonObject parent, String key) {
        JsonElement e = parent.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
    }

    private static JsonArray arr(JsonObject parent, String key) {
        JsonElement e = parent.get(key);
        return e != null && e.isJsonArray() ? e.getAsJsonArray() : new JsonArray();
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
    }

    private static boolean bool(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() && e.getAsBoolean();
    }

    private static double num(JsonObject o, String key) {
        JsonElement e = o.get(key);
        if (e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) {
            return e.getAsDouble();
        }
        return 0;
    }
}
