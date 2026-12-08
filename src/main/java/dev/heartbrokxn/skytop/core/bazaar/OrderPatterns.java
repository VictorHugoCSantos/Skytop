package dev.heartbrokxn.skytop.core.bazaar;

import java.util.List;

/**
 * Registry of verified Bazaar chat formats. It is EMPTY on purpose: no real Hypixel chat samples were
 * available while Skytop 1.2 was written, and inventing message formats would produce wrong results. Real
 * lines are collected with the optional local sample recorder (see docs/BAZAAR_DETECTION.md) and added here
 * one by one, each with its sample line.
 */
public final class OrderPatterns {

    private static final List<OrderPattern> VERIFIED = List.of();

    private OrderPatterns() {}

    public static List<OrderPattern> verified() {
        return VERIFIED;
    }
}
