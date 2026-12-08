package dev.heartbrokxn.skytop.core.items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Turns the legacy (1.8 style) {@code material} names of the Hypixel item list into candidate modern item ids.
 * The first candidate that exists in the game's registry is used for the icon; if none exists the interface
 * draws a plain letter tile. The alias table is intentionally partial: it only holds renames that are certain.
 */
public final class MaterialNames {

    private static final Map<String, String> ALIASES = Map.ofEntries(
            Map.entry("SKULL_ITEM", "player_head"), Map.entry("RAW_FISH", "cod"), Map.entry("COOKED_FISH", "cooked_cod"),
            Map.entry("SULPHUR", "gunpowder"), Map.entry("INK_SACK", "ink_sac"), Map.entry("WORKBENCH", "crafting_table"),
            Map.entry("LOG", "oak_log"), Map.entry("LEAVES", "oak_leaves"), Map.entry("EMPTY_MAP", "map"),
            Map.entry("BOOK_AND_QUILL", "writable_book"), Map.entry("EYE_OF_ENDER", "ender_eye"),
            Map.entry("NETHER_STALK", "nether_wart"), Map.entry("CARROT_ITEM", "carrot"), Map.entry("POTATO_ITEM", "potato"),
            Map.entry("MELON", "melon_slice"), Map.entry("SEEDS", "wheat_seeds"), Map.entry("FIREBALL", "fire_charge"),
            Map.entry("EXP_BOTTLE", "experience_bottle"), Map.entry("SMOOTH_BRICK", "stone_bricks"),
            Map.entry("QUARTZ_ORE", "nether_quartz_ore"), Map.entry("WEB", "cobweb"), Map.entry("THIN_GLASS", "glass_pane"),
            Map.entry("IRON_FENCE", "iron_bars"), Map.entry("MYCEL", "mycelium"), Map.entry("CLAY_BALL", "clay_ball"),
            Map.entry("GOLD_RECORD", "music_disc_13"), Map.entry("WATCH", "clock"), Map.entry("SAPLING", "oak_sapling"),
            Map.entry("REDSTONE_TORCH_ON", "redstone_torch"), Map.entry("DIODE", "repeater"), Map.entry("COMMAND", "command_block"));

    private MaterialNames() {}

    /** Ordered candidates, most specific first. Empty when the material is blank or malformed. */
    public static List<String> candidates(String material) {
        if (material == null) {
            return List.of();
        }
        String m = material.strip().toUpperCase(Locale.ROOT);
        if (!m.matches("[A-Z0-9_]{1,64}")) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        String alias = ALIASES.get(m);
        if (alias != null) {
            out.add(alias);
        }
        String tool = toolRename(m);
        if (tool != null) {
            out.add(tool);
        }
        out.add(m.toLowerCase(Locale.ROOT));
        return out;
    }

    private static String toolRename(String m) {
        String s = m;
        if (s.startsWith("WOOD_") && s.matches("WOOD_(SWORD|PICKAXE|AXE|SPADE|HOE)")) {
            s = "WOODEN_" + s.substring(5);
        } else if (s.startsWith("GOLD_") && s.matches("GOLD_(SWORD|PICKAXE|AXE|SPADE|HOE|HELMET|CHESTPLATE|LEGGINGS|BOOTS)")) {
            s = "GOLDEN_" + s.substring(5);
        }
        if (s.endsWith("_SPADE")) {
            s = s.substring(0, s.length() - 6) + "_SHOVEL";
        }
        return s.equals(m) ? null : s.toLowerCase(Locale.ROOT);
    }
}
