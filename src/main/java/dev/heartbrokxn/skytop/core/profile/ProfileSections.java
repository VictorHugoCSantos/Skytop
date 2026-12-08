package dev.heartbrokxn.skytop.core.profile;

import dev.heartbrokxn.skytop.core.profile.LevelTables.Level;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Dungeons;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Item;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Member;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Pet;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Profile;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Slayer;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/** Turns a parsed profile into the titled text panels the viewer draws. Pure text, no Minecraft classes. */
public final class ProfileSections {

    public enum Tab {
        GENERAL("Geral"), SKILLS("Skills"), DUNGEONS("Dungeons"), SLAYER("Slayer"), EQUIPMENT("Equipment"),
        PETS("Pets"), ACCESSORIES("Accessories");

        public final String label;

        Tab(String label) {
            this.label = label;
        }
    }

    public enum Tone { NORMAL, MUTED, GOOD, BAD }

    /** {@code progress} is 0..1 for a bar, or -1 for none. */
    public record Line(String label, String value, double progress, Tone tone) {
        static Line of(String label, String value) {
            return new Line(label, value, -1, Tone.NORMAL);
        }

        static Line note(String text) {
            return new Line(text, "", -1, Tone.MUTED);
        }
    }

    public record Section(String title, List<Line> lines) {}

    /** Display order of the ten skills of the General panel and the Skills tab. */
    public static final List<String> SKILLS = List.of("MINING", "FARMING", "COMBAT", "FORAGING", "FISHING",
            "ENCHANTING", "ALCHEMY", "TAMING", "CARPENTRY", "RUNECRAFTING");
    /** Skills that count for the skill average (the others are cosmetic or side skills). */
    static final List<String> AVERAGE = List.of("MINING", "FARMING", "COMBAT", "FORAGING", "FISHING", "ENCHANTING",
            "ALCHEMY", "TAMING");
    public static final Map<String, String> SLAYERS = new LinkedHashMap<>();
    private static final List<String> ESSENCE = List.of("WITHER", "SPIDER", "UNDEAD", "DRAGON", "GOLD", "DIAMOND",
            "ICE", "CRIMSON");

    static {
        SLAYERS.put("zombie", "Revenant Horror");
        SLAYERS.put("spider", "Tarantula Broodfather");
        SLAYERS.put("wolf", "Sven Packmaster");
        SLAYERS.put("enderman", "Voidgloom Seraph");
        SLAYERS.put("blaze", "Inferno Demonlord");
        SLAYERS.put("vampire", "Riftstalker Bloodfiend");
    }

    private ProfileSections() {}

    public static List<Section> build(Tab tab, Profile profile, LevelTables levels) {
        Member m = profile.member();
        return switch (tab) {
            case GENERAL -> List.of(info(profile, levels), skillsShort(m, levels), slayersShort(m, levels), essence(m));
            case SKILLS -> List.of(skillsDetailed(m, levels));
            case DUNGEONS -> List.of(dungeons(m.dungeons(), levels));
            case SLAYER -> List.of(slayersDetailed(m, levels));
            case EQUIPMENT -> List.of(equipment(m));
            case PETS -> List.of(pets(m));
            case ACCESSORIES -> List.of(accessories(m));
        };
    }

    // ---- General ----

    private static Section info(Profile p, LevelTables levels) {
        Member m = p.member();
        List<Line> l = new ArrayList<>();
        l.add(Line.of("Purse", m.hasCurrencies() ? num(m.purse()) : "hidden by API settings"));
        l.add(Line.of("Bank", p.bankKnown() ? num(p.bank()) : "hidden by API settings"));
        l.add(new Line("Cookie Buff", m.cookieActive() ? "Active" : "Inactive", -1, m.cookieActive() ? Tone.GOOD : Tone.MUTED));
        l.add(Line.of("SkyBlock Level", m.skyblockXp() > 0 ? String.valueOf(m.skyblockLevel()) : "unknown"));
        l.add(Line.of("First Join", m.firstJoinMillis() > 0 ? date(m.firstJoinMillis()) : "unknown"));
        double avg = skillAverage(m, levels);
        l.add(Line.of("Skill Average", avg < 0 ? "unknown" : String.format(Locale.ROOT, "%.2f", avg)));
        l.add(Line.of("Fairy Souls", String.valueOf(m.fairySouls())));
        l.add(new Line("Net Worth", "not calculated", -1, Tone.MUTED));
        return new Section("Info", l);
    }

    private static Section skillsShort(Member m, LevelTables levels) {
        List<Line> l = new ArrayList<>();
        for (String skill : SKILLS) {
            l.add(skillLine(m, levels, skill, false));
        }
        return new Section("Skills", l);
    }

    private static Section slayersShort(Member m, LevelTables levels) {
        List<Line> l = new ArrayList<>();
        for (Map.Entry<String, String> e : SLAYERS.entrySet()) {
            Slayer s = m.slayers().get(e.getKey());
            l.add(Line.of(e.getValue().split(" ")[0], s == null ? "no data" : slayerLevel(e.getKey(), s, levels)));
        }
        return new Section("Slayer", l);
    }

    private static Section essence(Member m) {
        List<Line> l = new ArrayList<>();
        TreeSet<String> extra = new TreeSet<>(m.essence().keySet());
        extra.removeAll(ESSENCE);
        List<String> order = new ArrayList<>(ESSENCE);
        order.addAll(extra);
        for (String type : order) {
            l.add(Line.of(title(type), m.hasCurrencies() ? String.valueOf(m.essence().getOrDefault(type, 0L)) : "hidden"));
        }
        return new Section("Essence", l);
    }

    // ---- Skills ----

    private static Section skillsDetailed(Member m, LevelTables levels) {
        List<Line> l = new ArrayList<>();
        if (!m.hasSkills()) {
            l.add(Line.note("Skill data is hidden by this player's API settings."));
        }
        if (!levels.hasSkills()) {
            l.add(Line.note("Level table not loaded; showing experience only."));
        }
        for (String skill : SKILLS) {
            l.add(skillLine(m, levels, skill, true));
        }
        double avg = skillAverage(m, levels);
        if (avg >= 0) {
            l.add(Line.note("Skill average " + String.format(Locale.ROOT, "%.2f", avg)
                    + " (8 skills; without Carpentry, Runecrafting and Social)"));
        }
        return new Section("Skills", l);
    }

    private static Line skillLine(Member m, LevelTables levels, String skill, boolean bar) {
        Double xp = m.skillXp().get(skill);
        if (xp == null) {
            return new Line(title(skill), m.hasSkills() ? "0" : "hidden", -1, Tone.MUTED);
        }
        Level lv = levels.skill(skill, xp);
        if (lv == null) {
            return Line.of(title(skill), num(xp) + " xp");
        }
        String value = lv.level() >= lv.max() ? lv.level() + " (max)" : lv.level() + "  " + num(xp) + " xp";
        return new Line(title(skill), value, bar ? lv.progress() : -1, Tone.NORMAL);
    }

    /** Average level over the eight counted skills; -1 when any of them is unknown. */
    static double skillAverage(Member m, LevelTables levels) {
        if (!m.hasSkills() || !levels.hasSkills()) {
            return -1;
        }
        double sum = 0;
        for (String skill : AVERAGE) {
            Level lv = levels.skill(skill, m.skillXp().getOrDefault(skill, 0.0));
            if (lv == null) {
                return -1;
            }
            sum += lv.level() + (lv.level() < lv.max() ? lv.progress() : 0);
        }
        return sum / AVERAGE.size();
    }

    // ---- Dungeons ----

    private static Section dungeons(Dungeons d, LevelTables levels) {
        List<Line> l = new ArrayList<>();
        Level cata = levels.catacombs(d.catacombsXp());
        l.add(new Line("Catacombs", cata.level() + "  " + num(d.catacombsXp()) + " xp", cata.progress(), Tone.NORMAL));
        if (d.masterXp() > 0) {
            l.add(Line.of("Master Mode xp", num(d.masterXp())));
        }
        l.add(Line.of("Secrets found", num(d.secrets())));
        l.add(Line.of("Selected class", d.selectedClass().isEmpty() ? "none" : title(d.selectedClass())));
        for (Map.Entry<String, Double> e : d.classXp().entrySet()) {
            Level c = levels.catacombs(e.getValue());
            l.add(new Line(title(e.getKey()), c.level() + "  " + num(e.getValue()) + " xp", c.progress(), Tone.NORMAL));
        }
        if (d.classXp().isEmpty() && d.catacombsXp() == 0) {
            l.add(Line.note("No dungeon data for this profile."));
        }
        return new Section("Dungeons", l);
    }

    // ---- Slayer ----

    private static Section slayersDetailed(Member m, LevelTables levels) {
        List<Line> l = new ArrayList<>();
        for (Map.Entry<String, String> e : SLAYERS.entrySet()) {
            Slayer s = m.slayers().get(e.getKey());
            if (s == null) {
                l.add(new Line(e.getValue(), "no data", -1, Tone.MUTED));
                continue;
            }
            Level lv = levels.slayer(e.getKey(), s.xp());
            l.add(new Line(e.getValue(), slayerLevel(e.getKey(), s, levels), lv == null ? -1 : lv.progress(), Tone.NORMAL));
            StringBuilder kills = new StringBuilder();
            for (Map.Entry<Integer, Integer> k : s.killsByTier().entrySet()) {
                kills.append(kills.length() == 0 ? "" : "  ").append("T").append(k.getKey()).append(": ").append(k.getValue());
            }
            if (kills.length() > 0) {
                l.add(Line.note("   Kills  " + kills));
            }
        }
        return new Section("Slayer", l);
    }

    private static String slayerLevel(String type, Slayer s, LevelTables levels) {
        Level lv = levels.slayer(type, s.xp());
        return lv == null ? num(s.xp()) + " xp" : lv.level() + "  " + num(s.xp()) + " xp";
    }

    // ---- Equipment, pets, accessories ----

    private static Section equipment(Member m) {
        List<Line> l = new ArrayList<>();
        if (m.gear() == null || (m.gear().armor() == null && m.gear().equipment() == null)) {
            l.add(Line.note("Inventory data is not available (the player may have the inventory API off)."));
            return new Section("Equipment", l);
        }
        String[] slots = {"Helmet", "Chestplate", "Leggings", "Boots"};
        List<Item> armor = m.gear().armor();
        if (armor != null) {
            // the API stores armor boots first
            for (int i = 0; i < slots.length; i++) {
                int idx = slots.length - 1 - i;
                l.add(itemLine(slots[i], idx < armor.size() ? armor.get(idx) : null));
            }
        }
        List<Item> eq = m.gear().equipment();
        if (eq != null) {
            String[] names = {"Necklace", "Cloak", "Belt", "Gloves"};
            for (int i = 0; i < names.length; i++) {
                l.add(itemLine(names[i], i < eq.size() ? eq.get(i) : null));
            }
        }
        return new Section("Equipment", l);
    }

    private static Line itemLine(String slot, Item item) {
        if (item == null || item.id().isEmpty()) {
            return new Line(slot, "empty", -1, Tone.MUTED);
        }
        return Line.of(slot, item.name());
    }

    private static Section pets(Member m) {
        List<Line> l = new ArrayList<>();
        if (m.pets().isEmpty()) {
            l.add(Line.note("No pets found (or hidden by API settings)."));
            return new Section("Pets", l);
        }
        List<Pet> sorted = new ArrayList<>(m.pets());
        sorted.sort(Comparator.comparing(Pet::active).reversed().thenComparing(Comparator.comparingDouble(Pet::exp).reversed()));
        for (Pet p : sorted) {
            String held = p.heldItem().isEmpty() || p.heldItem().equals("null") ? "" : "  holds " + title(p.heldItem());
            l.add(new Line((p.active() ? "* " : "") + title(p.type()),
                    title(p.tier()) + "  " + num(p.exp()) + " xp" + held, -1, p.active() ? Tone.GOOD : Tone.NORMAL));
        }
        l.add(Line.note("* = active pet. Pet levels are not computed."));
        return new Section("Pets (" + m.pets().size() + ")", l);
    }

    private static Section accessories(Member m) {
        List<Line> l = new ArrayList<>();
        List<Item> bag = m.gear() == null ? null : m.gear().accessories();
        if (bag == null) {
            l.add(Line.note("Accessory bag data is not available (the player may have the inventory API off)."));
            return new Section("Accessories", l);
        }
        List<Item> real = bag.stream().filter(i -> !i.id().isEmpty()).toList();
        for (Item i : real) {
            l.add(Line.of(i.name(), i.count() > 1 ? "x" + i.count() : ""));
        }
        l.add(Line.note("Magical power is not calculated."));
        return new Section("Accessories (" + real.size() + ")", l);
    }

    // ---- formatting ----

    static String num(double v) {
        if (Math.abs(v - Math.rint(v)) < 0.005) {
            return String.format(Locale.ROOT, "%,d", (long) Math.rint(v));
        }
        return String.format(Locale.ROOT, "%,.1f", v);
    }

    static String date(long millis) {
        return DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT).withZone(ZoneOffset.UTC).format(Instant.ofEpochMilli(millis));
    }

    /** "ENDER_DRAGON" becomes "Ender Dragon". */
    static String title(String id) {
        if (id == null || id.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String part : id.toLowerCase(Locale.ROOT).split("_")) {
            if (part.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
    }
}
