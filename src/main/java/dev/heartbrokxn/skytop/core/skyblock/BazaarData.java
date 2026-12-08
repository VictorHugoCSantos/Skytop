package dev.heartbrokxn.skytop.core.skyblock;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Parsed Bazaar snapshot from the public Hypixel endpoint {@code /v2/skyblock/bazaar}
 * (no API key needed). Pure data and parsing; fetching is done by the Bazaar module.
 */
public final class BazaarData {

    public record Product(String id, double buyPrice, double sellPrice, long buyVolume, long sellVolume) {
        /** Price you pay for an instant buy (lowest sell offer). */
        public double instantBuy() {
            return buyPrice;
        }

        /** Price you get for an instant sell (highest buy order). */
        public double instantSell() {
            return sellPrice;
        }

        public double spread() {
            return buyPrice - sellPrice;
        }

        /** Spread as a percentage of the instant-buy price; 0 when unknown. */
        public double spreadPercent() {
            return buyPrice <= 0 ? 0 : spread() / buyPrice * 100.0;
        }
    }

    private final Map<String, Product> products;
    private final long lastUpdated;

    private BazaarData(Map<String, Product> products, long lastUpdated) {
        this.products = Collections.unmodifiableMap(products);
        this.lastUpdated = lastUpdated;
    }

    public static BazaarData empty() {
        return new BazaarData(Map.of(), 0);
    }

    public boolean isEmpty() {
        return products.isEmpty();
    }

    public int size() {
        return products.size();
    }

    public long lastUpdated() {
        return lastUpdated;
    }

    public Optional<Product> find(String id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(products.get(id.strip().toUpperCase(Locale.ROOT).replace(' ', '_')));
    }

    public Map<String, Product> all() {
        return products;
    }

    /**
     * Parses the API response. Returns empty data when {@code success} is false or the shape is unexpected.
     * Each product is read defensively so one bad entry never loses the whole snapshot.
     */
    public static BazaarData parse(String json) {
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) {
                return empty();
            }
            JsonObject root = parsed.getAsJsonObject();
            if (!root.has("success") || !root.get("success").getAsBoolean() || !root.has("products")
                    || !root.get("products").isJsonObject()) {
                return empty();
            }
            long updated = root.has("lastUpdated") && root.get("lastUpdated").isJsonPrimitive()
                    ? root.get("lastUpdated").getAsLong() : 0;
            Map<String, Product> map = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("products").entrySet()) {
                Product p = parseProduct(entry.getKey(), entry.getValue());
                if (p != null) {
                    map.put(entry.getKey().toUpperCase(Locale.ROOT), p);
                }
            }
            return new BazaarData(map, updated);
        } catch (RuntimeException e) {
            return empty();
        }
    }

    private static Product parseProduct(String id, JsonElement element) {
        try {
            if (!element.isJsonObject()) {
                return null;
            }
            JsonObject quick = element.getAsJsonObject().getAsJsonObject("quick_status");
            if (quick == null) {
                return null;
            }
            double buy = number(quick, "buyPrice");
            double sell = number(quick, "sellPrice");
            if (buy < 0 || sell < 0) {
                return null;
            }
            return new Product(id, buy, sell, (long) number(quick, "buyVolume"), (long) number(quick, "sellVolume"));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static double number(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonPrimitive()) {
            return -1;
        }
        double d = o.get(key).getAsDouble();
        return Double.isNaN(d) || Double.isInfinite(d) ? -1 : d;
    }
}
