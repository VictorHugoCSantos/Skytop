package dev.heartbrokxn.skytop.core.diana;

import dev.heartbrokxn.skytop.core.skyblock.BazaarData;

import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Names and Bazaar ids of Diana drops. Names come from chat; the Bazaar ids are best effort (taken from the
 * reference mods' drop lists): an id the Bazaar does not list simply has no price and is reported as unpriced.
 */
public final class DianaItems {

    private static final Pattern BOOK = Pattern.compile("^Enchanted Book\\b.*");
    private static final Pattern LOOTING7 = Pattern.compile(".*Looting (?:7|VII)\\b.*");

    private static final Map<String, String> BAZAAR_IDS = Map.ofEntries(
            Map.entry("Griffin Feather", "GRIFFIN_FEATHER"),
            Map.entry("Daedalus Stick", "DAEDALUS_STICK"),
            Map.entry("Minos Relic", "MINOS_RELIC"),
            Map.entry("Shimmering Wool", "SHIMMERING_WOOL"),
            Map.entry("Manti-core", "MANTI_CORE"),
            Map.entry("Brain Food", "BRAIN_FOOD"),
            Map.entry("Ancient Claw", "ANCIENT_CLAW"),
            Map.entry("Enchanted Ancient Claw", "ENCHANTED_ANCIENT_CLAW"),
            Map.entry("Washed-up Souvenir", "WASHED_UP_SOUVENIR"),
            Map.entry("Antique Remedies", "ANTIQUE_REMEDIES"),
            Map.entry("Cretan Urn", "CRETAN_URN"),
            Map.entry("Mythos Fragment", "MYTHOS_FRAGMENT"),
            Map.entry("Chimera", "ENCHANTMENT_ULTIMATE_CHIMERA_1"));

    private DianaItems() {}

    /** A short stable name: magic find text removed, enchanted books reduced to the enchantment. */
    public static String canonical(String chatName) {
        String n = chatName == null ? "" : chatName.strip();
        int mf = n.indexOf(" (+");
        if (mf > 0) {
            n = n.substring(0, mf).strip();
        }
        if (BOOK.matcher(n).matches()) {
            if (n.contains("Chimera")) {
                return "Chimera";
            }
            if (LOOTING7.matcher(n).matches()) {
                return "Looting 7";
            }
        }
        return n.length() > 60 ? n.substring(0, 60) : n;
    }

    public static Optional<String> bazaarId(String canonicalName) {
        return Optional.ofNullable(BAZAAR_IDS.get(canonicalName));
    }

    /** Instant-sell value of one item, when the Bazaar lists it. */
    public static Optional<Double> unitValue(String canonicalName, BazaarData bazaar) {
        if (bazaar == null || bazaar.isEmpty()) {
            return Optional.empty();
        }
        return bazaarId(canonicalName).flatMap(bazaar::find).map(BazaarData.Product::instantSell).filter(v -> v > 0);
    }
}
