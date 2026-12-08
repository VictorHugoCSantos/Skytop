package dev.heartbrokxn.skytop.core.diana;

import dev.heartbrokxn.skytop.core.event.Events;

import java.util.Optional;

/**
 * Recognises the particle bursts that mark a Griffin burrow. The signatures (particle, count, speed and
 * spread) are the ones used by SkyHanni for Minecraft 1.21+; they have NOT been checked against the game
 * with Skytop. Values are compared with a small tolerance because the packet stores floats.
 */
public final class BurrowParticles {

    public enum Kind { ENCHANT_MARKER, START, MOB, TREASURE }

    private static final float SPEED_TOL = 0.002f;
    private static final float OFFSET_TOL = 0.015f;

    private BurrowParticles() {}

    public static Optional<Kind> classify(Events.ParticleEvent p) {
        String t = p.type();
        if (t.equals("enchanted_hit") && p.count() == 4 && speed(p, 0.01f) && offset(p, 0.5f, 0.1f, 0.5f)) {
            return Optional.of(Kind.START);
        }
        if (t.equals("crit") && p.count() == 3 && speed(p, 0.01f) && offset(p, 0.5f, 0.1f, 0.5f)) {
            return Optional.of(Kind.MOB);
        }
        if (t.equals("dripping_lava") && p.count() == 2 && speed(p, 0.01f) && offset(p, 0.35f, 0.1f, 0.35f)) {
            return Optional.of(Kind.TREASURE);
        }
        if (t.equals("enchant") && p.count() == 5 && speed(p, 0.05f) && offset(p, 0.5f, 0.4f, 0.5f)) {
            return Optional.of(Kind.ENCHANT_MARKER);
        }
        return Optional.empty();
    }

    private static boolean speed(Events.ParticleEvent p, float expected) {
        return Math.abs(p.speed() - expected) <= SPEED_TOL;
    }

    private static boolean offset(Events.ParticleEvent p, float x, float y, float z) {
        return Math.abs(p.dx() - x) <= OFFSET_TOL && Math.abs(p.dy() - y) <= OFFSET_TOL && Math.abs(p.dz() - z) <= OFFSET_TOL;
    }
}
