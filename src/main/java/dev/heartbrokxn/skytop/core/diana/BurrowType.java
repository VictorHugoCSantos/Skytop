package dev.heartbrokxn.skytop.core.diana;

/** What a Griffin burrow holds, as shown by its particles. */
public enum BurrowType {
    START("Start"), MOB("Mob"), TREASURE("Treasure"), UNKNOWN("Unknown");

    private final String label;

    BurrowType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
