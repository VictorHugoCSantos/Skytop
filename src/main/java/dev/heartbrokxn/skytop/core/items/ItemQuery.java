package dev.heartbrokxn.skytop.core.items;

import java.util.EnumSet;
import java.util.Set;

/** What the browser asks for: text, rarity filter, parent-group filter and ordering. */
public record ItemQuery(String text, Set<Rarity> rarities, String topGroup, Sort sort) {

    public enum Sort { NAME, RARITY }

    public ItemQuery {
        text = text == null ? "" : text.strip();
        rarities = rarities == null || rarities.isEmpty() ? EnumSet.noneOf(Rarity.class) : EnumSet.copyOf(rarities);
        topGroup = topGroup == null ? "" : topGroup;
        sort = sort == null ? Sort.NAME : sort;
    }

    public static ItemQuery all() {
        return new ItemQuery("", null, "", Sort.NAME);
    }

    public boolean isUnfiltered() {
        return text.isEmpty() && rarities.isEmpty() && topGroup.isEmpty();
    }
}
