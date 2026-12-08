package dev.heartbrokxn.skytop.core.items;

import java.util.Map;

/**
 * One SkyBlock item after normalisation. Only fields that exist in the data are filled; everything else is
 * empty or {@code -1}, and the interface shows nothing for it instead of inventing values.
 */
public record ItemEntry(String id, String name, String material, Rarity rarity, String category,
                        String description, String obtainment, double npcSellPrice, boolean hasSkin,
                        Map<String, Double> stats) {

    public boolean hasCategory() {
        return !category.isEmpty();
    }

    public boolean hasNpcPrice() {
        return npcSellPrice >= 0;
    }
}
