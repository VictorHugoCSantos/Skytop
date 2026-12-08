package dev.heartbrokxn.skytop.core.profile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * XP to level conversion.
 * <ul>
 *   <li>Skill tables come from Hypixel's public {@code /v2/resources/skyblock/skills} (not embedded).</li>
 *   <li>The Catacombs table and the slayer thresholds are embedded constants; they are not published by the
 *       API. See docs/PROFILE_VIEWER.md for the verification status.</li>
 * </ul>
 */
public final class LevelTables {

    /** XP needed for each single level 1..50 of Catacombs and dungeon classes (sums to 569,809,640). */
    private static final double[] CATACOMBS_STEPS = {
            50, 75, 110, 160, 230, 330, 470, 670, 950, 1340, 1890, 2665, 3760, 5260, 7380, 10300, 14400, 20000,
            27600, 38000, 52500, 71500, 97000, 132000, 180000, 243000, 328000, 445000, 600000, 800000, 1065000,
            1410000, 1900000, 2500000, 3300000, 4300000, 5600000, 7200000, 9200000, 12000000, 15000000, 19000000,
            24000000, 30000000, 38000000, 48000000, 60000000, 75000000, 93000000, 116250000};
    private static final double[] CATACOMBS = cumulative(CATACOMBS_STEPS);
    private static final double CATACOMBS_PER_LEVEL_AFTER_50 = 200_000_000;

    /** Cumulative XP thresholds for slayer level 1..9 (level 5 for vampire). */
    private static final Map<String, double[]> SLAYER = Map.of(
            "zombie", new double[]{5, 15, 200, 1000, 5000, 20000, 100000, 400000, 1000000},
            "spider", new double[]{5, 25, 200, 1000, 5000, 20000, 100000, 400000, 1000000},
            "wolf", new double[]{10, 30, 250, 1500, 5000, 20000, 100000, 400000, 1000000},
            "enderman", new double[]{10, 30, 250, 1500, 5000, 20000, 100000, 400000, 1000000},
            "blaze", new double[]{10, 30, 250, 1500, 5000, 20000, 100000, 400000, 1000000},
            "vampire", new double[]{20, 75, 240, 840, 2400});

    private static double[] cumulative(double[] steps) {
        double[] out = new double[steps.length];
        double sum = 0;
        for (int i = 0; i < steps.length; i++) {
            sum += steps[i];
            out[i] = sum;
        }
        return out;
    }

    public record Level(int level, int max, double progress) {}

    private final Map<String, double[]> skills;

    public LevelTables(Map<String, double[]> skills) {
        this.skills = Map.copyOf(skills);
    }

    public static LevelTables empty() {
        return new LevelTables(Map.of());
    }

    /** Parses the skills resource. Throws {@link IllegalArgumentException} when it is unusable. */
    public static LevelTables parseSkillsResource(String json) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            if (!root.has("success") || !root.get("success").getAsBoolean()) {
                throw new IllegalArgumentException("Skills resource: success is not true");
            }
            JsonObject skills = root.getAsJsonObject("skills");
            Map<String, double[]> out = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> e : skills.entrySet()) {
                JsonArray levels = e.getValue().getAsJsonObject().getAsJsonArray("levels");
                List<Double> needed = new ArrayList<>();
                for (JsonElement l : levels) {
                    needed.add(l.getAsJsonObject().get("totalExpRequired").getAsDouble());
                }
                double[] arr = needed.stream().mapToDouble(Double::doubleValue).toArray();
                for (int i = 1; i < arr.length; i++) {
                    if (arr[i] < arr[i - 1]) {
                        throw new IllegalArgumentException("Skills resource: table not increasing for " + e.getKey());
                    }
                }
                if (arr.length > 0) {
                    out.put(e.getKey().toUpperCase(java.util.Locale.ROOT), arr);
                }
            }
            if (out.isEmpty()) {
                throw new IllegalArgumentException("Skills resource: no skills");
            }
            return new LevelTables(out);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Skills resource: unexpected format");
        }
    }

    public boolean hasSkills() {
        return !skills.isEmpty();
    }

    /** Level of a skill ("FARMING"), or {@code null} when that skill's table is not loaded. */
    public Level skill(String skillName, double xp) {
        double[] table = skills.get(skillName.toUpperCase(java.util.Locale.ROOT));
        return table == null ? null : fromTable(table, xp, false);
    }

    public Level catacombs(double xp) {
        Level base = fromTable(CATACOMBS, xp, true);
        return base;
    }

    /** Slayer level or {@code null} for an unknown slayer type. */
    public Level slayer(String type, double xp) {
        double[] table = SLAYER.get(type);
        return table == null ? null : fromTable(table, xp, false);
    }

    public static boolean knowsSlayer(String type) {
        return SLAYER.containsKey(type);
    }

    private static Level fromTable(double[] table, double xp, boolean openEnded) {
        int level = 0;
        while (level < table.length && xp >= table[level]) {
            level++;
        }
        if (level < table.length) {
            double prev = level == 0 ? 0 : table[level - 1];
            return new Level(level, table.length, (xp - prev) / (table[level] - prev));
        }
        if (openEnded) {
            double beyond = xp - table[table.length - 1];
            int extra = (int) (beyond / CATACOMBS_PER_LEVEL_AFTER_50);
            return new Level(table.length + extra, table.length,
                    (beyond - extra * CATACOMBS_PER_LEVEL_AFTER_50) / CATACOMBS_PER_LEVEL_AFTER_50);
        }
        return new Level(table.length, table.length, 1.0);
    }
}
