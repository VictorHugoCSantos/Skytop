package dev.heartbrokxn.skytop.core.items;

import dev.heartbrokxn.skytop.core.util.Text;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Puts every item under a parent group and a child group, using only what the data says:
 * the {@code category} field when present, and otherwise the shared first word of the item id
 * (for example many items starting with {@code ENCHANTED_} become one family).
 * The Hypixel list has no "mining / farming / fishing" tags, so materials are grouped by family, not by activity.
 */
final class ItemGrouping {

    static final String MATERIALS = "Materials and misc";
    static final String OTHER = "Other";
    /** Parent groups in display order; any other parent follows alphabetically. */
    static final List<String> TOP_ORDER = List.of("Weapons", "Armor", "Equipment", "Accessories", "Tools",
            "Reforging", "Storage", MATERIALS, OTHER);

    /** A first word shared by at least this many category-less items forms its own family. */
    private static final int MIN_FAMILY = 8;

    private ItemGrouping() {}

    static Map<String, String[]> assign(List<ItemEntry> items) {
        Map<String, Integer> familySize = new HashMap<>();
        for (ItemEntry e : items) {
            if (!e.hasCategory()) {
                familySize.merge(firstWord(e.id()), 1, Integer::sum);
            }
        }
        Map<String, String[]> out = new HashMap<>(items.size() * 2);
        for (ItemEntry e : items) {
            if (e.hasCategory()) {
                out.put(e.id(), fromCategory(e.category()));
            } else {
                String word = firstWord(e.id());
                boolean family = familySize.getOrDefault(word, 0) >= MIN_FAMILY;
                out.put(e.id(), new String[] {MATERIALS, family ? Text.titleFromId(word) : "Miscellaneous"});
            }
        }
        return out;
    }

    static String firstWord(String id) {
        int i = id.indexOf('_');
        return i > 0 ? id.substring(0, i) : id;
    }

    static String[] fromCategory(String category) {
        return switch (category) {
            case "SWORD" -> new String[] {"Weapons", "Swords"};
            case "HELMET" -> new String[] {"Armor", "Helmets"};
            case "CHESTPLATE" -> new String[] {"Armor", "Chestplates"};
            case "LEGGINGS" -> new String[] {"Armor", "Leggings"};
            case "BOOTS" -> new String[] {"Armor", "Boots"};
            case "GLOVES", "BELT", "NECKLACE", "CLOAK", "BRACELET" ->
                    new String[] {"Equipment", Text.titleFromId(category)};
            case "ACCESSORY" -> new String[] {"Accessories", "Accessories"};
            case "FARMING_TOOL" -> new String[] {"Tools", "Farming tools"};
            case "REFORGE_STONE" -> new String[] {"Reforging", "Reforge stones"};
            case "SACK" -> new String[] {"Storage", "Sacks"};
            default -> fallback(category);
        };
    }

    /** Categories that were not seen in the sample used to write this table are sorted by their own name. */
    private static String[] fallback(String category) {
        String c = category.toUpperCase(Locale.ROOT);
        String title = Text.titleFromId(c);
        if (c.contains("SWORD") || c.contains("BOW") || c.contains("WAND") || c.contains("DAGGER")) {
            return new String[] {"Weapons", title};
        }
        if (c.endsWith("_TOOL") || c.contains("ROD") || c.contains("PICKAXE") || c.contains("AXE")
                || c.contains("HOE") || c.contains("SHOVEL") || c.contains("DRILL")) {
            return new String[] {"Tools", title};
        }
        return new String[] {OTHER, title};
    }

    static int topRank(String top) {
        int i = TOP_ORDER.indexOf(top);
        return i >= 0 ? i : TOP_ORDER.size() - 1;
    }
}
