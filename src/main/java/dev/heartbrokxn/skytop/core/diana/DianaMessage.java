package dev.heartbrokxn.skytop.core.diana;

/** What a chat line means for a Diana hunt. */
public sealed interface DianaMessage {

    /** A burrow was dug. {@code step} of {@code total} in the chain; {@code finished} when it was the last. */
    record BurrowDug(int step, int total, boolean finished) implements DianaMessage {}

    /** A creature came out of a burrow. {@code name} is exactly as written; {@code creature} may be unknown. */
    record MobSpawn(String name, DianaCreature creature) implements DianaMessage {}

    record Coins(long amount) implements DianaMessage {}

    /** A treasure item found in a burrow ("You dug out a ..."). */
    record TreasureItem(String name) implements DianaMessage {}

    /** A rare drop from a creature, with the magic find shown in the message (0 when absent). */
    record MobDrop(String name, int magicFind) implements DianaMessage {}

    record FollowArrows() implements DianaMessage {}

    record RitualInactive() implements DianaMessage {}
}
