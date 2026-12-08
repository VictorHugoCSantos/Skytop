package dev.heartbrokxn.skytop.core.skyblock;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Manual profit ledger for Bazaar flips. The player records what they bought and sold and the tracker
 * works out profit using the average cost of what they still hold and the Bazaar sell tax.
 * Nothing is read from the game: no orders are detected and nothing is automated.
 */
public final class FlipTracker {

    public static final int MAX_ITEMS = 64;
    public static final long MAX_QUANTITY = 2_000_000_000L;
    public static final double MAX_PRICE = 10_000_000_000.0;

    /** Outcome of a recorded trade. {@code profit} is only meaningful for sales. */
    public record Result(boolean ok, String message, double profit) {
        static Result fail(String message) {
            return new Result(false, message, 0);
        }
    }

    /** One trade of this session, for the history view. {@code profit} is 0 for purchases. */
    public record Trade(boolean sale, String item, long quantity, double unitPrice, double profit) {}

    /** What is still held of one item and what it cost on average. */
    public record Held(String item, long quantity, double averageCost) {}

    /** How many trades of the current session are remembered (older ones are dropped). */
    public static final int MAX_HISTORY = 30;

    private static final class Holding {
        long quantity;
        double totalCost;

        double average() {
            return quantity <= 0 ? 0 : totalCost / quantity;
        }
    }

    private final Map<String, Holding> holdings = new LinkedHashMap<>();
    private double sessionProfit;
    private int sessionSales;
    private double allTimeProfit;
    private final ArrayDeque<Trade> history = new ArrayDeque<>();

    private void remember(Trade trade) {
        history.addFirst(trade);
        while (history.size() > MAX_HISTORY) {
            history.removeLast();
        }
    }

    private static String key(String item) {
        return item == null ? "" : item.strip().toUpperCase(Locale.ROOT).replace(' ', '_');
    }

    public synchronized Result buy(String item, long quantity, double unitPrice) {
        String id = key(item);
        Result invalid = validate(id, quantity, unitPrice);
        if (invalid != null) {
            return invalid;
        }
        Holding h = holdings.get(id);
        if (h == null) {
            if (holdings.size() >= MAX_ITEMS) {
                return Result.fail("Too many different items held (" + MAX_ITEMS + "). Sell or reset first.");
            }
            h = new Holding();
            holdings.put(id, h);
        }
        h.quantity += quantity;
        h.totalCost += quantity * unitPrice;
        remember(new Trade(false, id, quantity, unitPrice, 0));
        return new Result(true, "Bought " + quantity + " " + id, 0);
    }

    /** Records a sale. {@code taxPercent} is what the Bazaar keeps, e.g. 1.25. */
    public synchronized Result sell(String item, long quantity, double unitPrice, double taxPercent) {
        String id = key(item);
        Result invalid = validate(id, quantity, unitPrice);
        if (invalid != null) {
            return invalid;
        }
        Holding h = holdings.get(id);
        if (h == null || h.quantity <= 0) {
            return Result.fail("You have no " + id + " recorded. Record the purchase first.");
        }
        if (quantity > h.quantity) {
            return Result.fail("Only " + h.quantity + " " + id + " recorded.");
        }
        double tax = Math.max(0, Math.min(taxPercent, 50));
        double cost = h.average() * quantity;
        double revenue = quantity * unitPrice * (1 - tax / 100.0);
        double profit = revenue - cost;
        h.quantity -= quantity;
        h.totalCost = h.quantity == 0 ? 0 : h.totalCost - cost;
        if (h.quantity == 0) {
            holdings.remove(id);
        }
        sessionProfit += profit;
        allTimeProfit += profit;
        sessionSales++;
        remember(new Trade(true, id, quantity, unitPrice, profit));
        return new Result(true, "Sold " + quantity + " " + id, profit);
    }

    private static Result validate(String id, long quantity, double unitPrice) {
        if (id.isEmpty() || id.length() > 64) {
            return Result.fail("Invalid item.");
        }
        if (quantity <= 0 || quantity > MAX_QUANTITY) {
            return Result.fail("Quantity must be between 1 and " + MAX_QUANTITY + ".");
        }
        if (Double.isNaN(unitPrice) || Double.isInfinite(unitPrice) || unitPrice <= 0 || unitPrice > MAX_PRICE) {
            return Result.fail("Invalid price.");
        }
        return null;
    }

    public synchronized double sessionProfit() {
        return sessionProfit;
    }

    public synchronized int sessionSales() {
        return sessionSales;
    }

    public synchronized double allTimeProfit() {
        return allTimeProfit;
    }

    public synchronized long held(String item) {
        Holding h = holdings.get(key(item));
        return h == null ? 0 : h.quantity;
    }

    public synchronized int heldItems() {
        return holdings.size();
    }

    /** Money tied up in items that were bought but not sold yet. */
    public synchronized double investedCost() {
        double sum = 0;
        for (Holding h : holdings.values()) {
            sum += h.totalCost;
        }
        return sum;
    }

    public synchronized void resetSession() {
        sessionProfit = 0;
        sessionSales = 0;
        history.clear();
    }

    /** Trades of this session, newest first. Not saved to disk: only the totals and what you hold are. */
    public synchronized List<Trade> recentTrades() {
        return List.copyOf(history);
    }

    /** Everything still held, in the order it was bought. */
    public synchronized List<Held> heldList() {
        List<Held> out = new ArrayList<>();
        for (Map.Entry<String, Holding> e : holdings.entrySet()) {
            out.add(new Held(e.getKey(), e.getValue().quantity, e.getValue().average()));
        }
        return out;
    }

    public synchronized void resetAll() {
        resetSession();
        holdings.clear();
        allTimeProfit = 0;
    }

    public synchronized JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("allTimeProfit", allTimeProfit);
        JsonArray arr = new JsonArray();
        for (Map.Entry<String, Holding> e : holdings.entrySet()) {
            JsonObject h = new JsonObject();
            h.addProperty("item", e.getKey());
            h.addProperty("quantity", e.getValue().quantity);
            h.addProperty("totalCost", e.getValue().totalCost);
            arr.add(h);
        }
        o.add("holdings", arr);
        return o;
    }

    /** Restores saved data; anything malformed is skipped rather than failing the whole load. */
    public synchronized void fromJson(JsonElement element) {
        holdings.clear();
        allTimeProfit = 0;
        if (element == null || !element.isJsonObject()) {
            return;
        }
        JsonObject o = element.getAsJsonObject();
        allTimeProfit = finite(o, "allTimeProfit");
        if (!o.has("holdings") || !o.get("holdings").isJsonArray()) {
            return;
        }
        for (JsonElement el : o.getAsJsonArray("holdings")) {
            try {
                if (holdings.size() >= MAX_ITEMS || !el.isJsonObject()) {
                    continue;
                }
                JsonObject h = el.getAsJsonObject();
                String id = key(h.get("item").getAsString());
                long qty = h.get("quantity").getAsLong();
                double cost = finite(h, "totalCost");
                if (id.isEmpty() || id.length() > 64 || qty <= 0 || qty > MAX_QUANTITY || cost < 0) {
                    continue;
                }
                Holding holding = new Holding();
                holding.quantity = qty;
                holding.totalCost = cost;
                holdings.put(id, holding);
            } catch (RuntimeException ignored) {
                // skip the bad entry
            }
        }
    }

    private static double finite(JsonObject o, String name) {
        try {
            double d = o.get(name).getAsDouble();
            return Double.isNaN(d) || Double.isInfinite(d) ? 0 : d;
        } catch (RuntimeException e) {
            return 0;
        }
    }
}
