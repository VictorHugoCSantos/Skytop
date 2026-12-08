package dev.heartbrokxn.skytop.core.items;

import java.util.Locale;

/** Item rarity as reported in the {@code tier} field. Unknown or missing values map to {@link #UNKNOWN}. */
public enum Rarity {
    COMMON("Common", 'f'),
    UNCOMMON("Uncommon", 'a'),
    RARE("Rare", '9'),
    EPIC("Epic", '5'),
    LEGENDARY("Legendary", '6'),
    MYTHIC("Mythic", 'd'),
    SPECIAL("Special", 'c'),
    UNKNOWN("Unknown", '7');

    private final String label;
    private final char colorCode;

    Rarity(String label, char colorCode) {
        this.label = label;
        this.colorCode = colorCode;
    }

    public String label() {
        return label;
    }

    /** Minecraft formatting code character used to colour the name, without the section sign. */
    public char colorCode() {
        return colorCode;
    }

    public static Rarity parse(String tier) {
        if (tier == null) {
            return UNKNOWN;
        }
        String t = tier.strip().toUpperCase(Locale.ROOT);
        for (Rarity r : values()) {
            if (r != UNKNOWN && r.name().equals(t)) {
                return r;
            }
        }
        return UNKNOWN;
    }
}
