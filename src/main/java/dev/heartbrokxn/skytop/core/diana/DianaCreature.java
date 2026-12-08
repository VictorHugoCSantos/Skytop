package dev.heartbrokxn.skytop.core.diana;

import java.util.Arrays;
import java.util.Optional;

/** Mythological creatures that can spawn from a Griffin burrow. Rare ones are the four hunted for drops. */
public enum DianaCreature {
    GAIA_CONSTRUCT("Gaia Construct", false),
    MINOTAUR("Minotaur", false),
    MINOS_CHAMPION("Minos Champion", false),
    SIAMESE_LYNXES("Siamese Lynxes", false),
    MINOS_HUNTER("Minos Hunter", false),
    CRETAN_BULL("Cretan Bull", false),
    HARPY("Harpy", false),
    STRANDED_NYMPH("Stranded Nymph", false),
    SPHINX("Sphinx", true),
    MINOS_INQUISITOR("Minos Inquisitor", true),
    KING_MINOS("King Minos", true),
    MANTICORE("Manticore", true);

    private final String display;
    private final boolean rare;

    DianaCreature(String display, boolean rare) {
        this.display = display;
        this.rare = rare;
    }

    public String display() {
        return display;
    }

    public boolean rare() {
        return rare;
    }

    /** Matches the name as it appears in the dig message; ignores case and surrounding spaces. */
    public static Optional<DianaCreature> byName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        String n = name.strip();
        return Arrays.stream(values()).filter(c -> c.display.equalsIgnoreCase(n)).findFirst();
    }
}
