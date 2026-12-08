package dev.heartbrokxn.skytop.core.skyblock;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.heartbrokxn.skytop.core.util.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * The public {@code /v2/resources/skyblock/election} response: the sitting mayor and minister, and, while an
 * election is open, the candidates with their votes. Only fields present in the response are filled.
 */
public record MayorData(long lastUpdated, Person mayor, Person minister, int electionYear,
                        List<Person> candidates) {

    public record Perk(String name, String description) {}

    public record Person(String key, String name, List<Perk> perks, long votes) {}

    public boolean hasElection() {
        return !candidates.isEmpty();
    }

    public long totalVotes() {
        long n = 0;
        for (Person p : candidates) {
            n += p.votes();
        }
        return n;
    }

    public static MayorData parse(String json) {
        JsonObject root;
        try {
            JsonElement el = JsonParser.parseString(json == null ? "" : json);
            if (!el.isJsonObject()) {
                throw new IllegalArgumentException("not an object");
            }
            root = el.getAsJsonObject();
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("malformed response", e);
        }
        if (!bool(root, "success")) {
            throw new IllegalArgumentException("response was not successful");
        }
        if (!root.has("mayor") || !root.get("mayor").isJsonObject()) {
            throw new IllegalArgumentException("no mayor in response");
        }
        JsonObject m = root.getAsJsonObject("mayor");
        Person mayor = person(m);
        if (mayor == null) {
            throw new IllegalArgumentException("mayor has no name");
        }
        Person minister = null;
        if (m.has("minister") && m.get("minister").isJsonObject()) {
            JsonObject mi = m.getAsJsonObject("minister");
            minister = person(mi);
            if (minister != null && mi.has("perk") && mi.get("perk").isJsonObject()) {
                Perk p = perk(mi.getAsJsonObject("perk"));
                minister = new Person(minister.key(), minister.name(), p == null ? List.of() : List.of(p), 0);
            }
        }
        int year = 0;
        List<Person> candidates = new ArrayList<>();
        if (root.has("current") && root.get("current").isJsonObject()) {
            JsonObject cur = root.getAsJsonObject("current");
            year = (int) Math.min(Integer.MAX_VALUE, num(cur, "year"));
            if (cur.has("candidates") && cur.get("candidates").isJsonArray()) {
                for (JsonElement c : cur.getAsJsonArray("candidates")) {
                    if (c.isJsonObject() && candidates.size() < 20) {
                        Person p = person(c.getAsJsonObject());
                        if (p != null) {
                            candidates.add(p);
                        }
                    }
                }
            }
        }
        return new MayorData(num(root, "lastUpdated"), mayor, minister, year, List.copyOf(candidates));
    }

    private static Person person(JsonObject o) {
        String name = Text.stripFormatting(str(o, "name")).strip();
        if (name.isEmpty()) {
            return null;
        }
        List<Perk> perks = new ArrayList<>();
        if (o.has("perks") && o.get("perks").isJsonArray()) {
            JsonArray arr = o.getAsJsonArray("perks");
            for (JsonElement e : arr) {
                if (e.isJsonObject() && perks.size() < 10) {
                    Perk p = perk(e.getAsJsonObject());
                    if (p != null) {
                        perks.add(p);
                    }
                }
            }
        }
        return new Person(str(o, "key"), clip(name, 40), List.copyOf(perks), num(o, "votes"));
    }

    private static Perk perk(JsonObject o) {
        String name = Text.stripFormatting(str(o, "name")).strip();
        if (name.isEmpty()) {
            return null;
        }
        return new Perk(clip(name, 60), clip(Text.stripFormatting(str(o, "description")).strip(), 300));
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
    }

    private static boolean bool(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsJsonPrimitive().isBoolean() && o.get(k).getAsBoolean();
    }

    private static long num(JsonObject o, String k) {
        try {
            return o.has(k) && o.get(k).isJsonPrimitive() ? Math.max(0, o.get(k).getAsLong()) : 0;
        } catch (RuntimeException e) {
            return 0;
        }
    }
}
