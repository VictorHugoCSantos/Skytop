package dev.heartbrokxn.skytop.core.skyblock;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The public {@code /v2/skyblock/firesales} response: a list of limited-time store sales. */
public record FireSaleData(List<Sale> sales) {

    public enum State { UPCOMING, ACTIVE, ENDED }

    /** {@code price} is in SkyBlock gems; {@code amount} is how many are for sale. */
    public record Sale(String itemId, long start, long end, int amount, int price) {
        /** Stable identity used to remember that a sale was already announced. */
        public String key() {
            return itemId + "@" + start;
        }

        public State stateAt(long now) {
            return now < start ? State.UPCOMING : now < end ? State.ACTIVE : State.ENDED;
        }
    }

    public static FireSaleData parse(String json) {
        JsonObject root;
        try {
            JsonElement el = JsonParser.parseString(json == null ? "" : json);
            if (!el.isJsonObject()) {
                throw new IllegalArgumentException("not an object");
            }
            root = el.getAsJsonObject();
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("malformed response", e);
        }
        if (!root.has("success") || !root.get("success").isJsonPrimitive() || !root.get("success").getAsBoolean()) {
            throw new IllegalArgumentException("response was not successful");
        }
        if (!root.has("sales") || !root.get("sales").isJsonArray()) {
            throw new IllegalArgumentException("no sales list");
        }
        List<Sale> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (JsonElement e : root.getAsJsonArray("sales")) {
            if (!e.isJsonObject() || out.size() >= 200) {
                continue;
            }
            try {
                JsonObject o = e.getAsJsonObject();
                String id = o.get("item_id").getAsString().strip();
                long start = o.get("start").getAsLong();
                long end = o.get("end").getAsLong();
                if (!id.matches("[A-Za-z0-9_:\\-]{1,100}") || start <= 0 || end <= start) {
                    continue;
                }
                int amount = o.has("amount") ? (int) Math.max(0, Math.min(Integer.MAX_VALUE, o.get("amount").getAsLong())) : 0;
                int price = o.has("price") ? (int) Math.max(0, Math.min(Integer.MAX_VALUE, o.get("price").getAsLong())) : 0;
                Sale s = new Sale(id, start, end, amount, price);
                if (seen.add(s.key())) {
                    out.add(s);
                }
            } catch (RuntimeException ignored) {
                // skip malformed sale
            }
        }
        out.sort((a, b) -> Long.compare(a.start(), b.start()));
        return new FireSaleData(List.copyOf(out));
    }
}
