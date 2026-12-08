package dev.heartbrokxn.skytop.core.diana;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.heartbrokxn.skytop.core.skyblock.BazaarData;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Follows a Diana hunt from chat messages: burrows dug, the chain step, creatures with "since" counters,
 * coins and drops, in a session and in an all-time total. Pure logic with an injected clock (milliseconds
 * passed in), so every behaviour is unit tested. Thread-safe through synchronisation.
 */
public final class DianaTracker {

    /** Chains run out after this long without a dig. */
    public static final long CHAIN_EXPIRE_MS = 30 * 60_000L;

    /** Something worth telling the user. */
    public record Notice(Kind kind, String title, String text) {
        public enum Kind { RARE_MOB, RARE_DROP, CHAIN_DONE }
    }

    /** Estimated value of the tracked drops, using instant-sell Bazaar prices where known. */
    public record Profit(long coins, double itemValue, int pricedKinds, long unpricedItems) {
        public double total() {
            return coins + itemValue;
        }
    }

    private final DianaStats total = new DianaStats();
    private final DianaStats session = new DianaStats();
    private int chainStep;
    private int chainTotal;
    private long lastDigAt;
    private long lastEventAt;
    private long sessionStart;
    private boolean ritualDenied;

    public synchronized List<Notice> apply(DianaMessage message, long now) {
        List<Notice> out = new ArrayList<>();
        if (message instanceof DianaMessage.BurrowDug d) {
            touch(now);
            total.burrowDug(d.finished());
            session.burrowDug(d.finished());
            lastDigAt = now;
            ritualDenied = false;
            if (d.finished()) {
                chainStep = 0;
                chainTotal = 0;
                out.add(new Notice(Notice.Kind.CHAIN_DONE, "Chain finished", d.total() + " burrows dug."));
            } else {
                chainStep = d.step();
                chainTotal = d.total();
            }
        } else if (message instanceof DianaMessage.MobSpawn m) {
            touch(now);
            long sinceBefore = total.creatureDug(m.creature());
            session.creatureDug(m.creature());
            if (m.creature() != null && m.creature().rare()) {
                out.add(new Notice(Notice.Kind.RARE_MOB, m.creature().display() + " dug out!",
                        sinceBefore + " creatures since the last one."));
            }
        } else if (message instanceof DianaMessage.Coins c) {
            touch(now);
            total.addCoins(c.amount());
            session.addCoins(c.amount());
        } else if (message instanceof DianaMessage.TreasureItem t) {
            touch(now);
            String name = DianaItems.canonical(t.name());
            total.addDrop(name);
            session.addDrop(name);
        } else if (message instanceof DianaMessage.MobDrop d) {
            touch(now);
            String name = DianaItems.canonical(d.name());
            total.addDrop(name);
            session.addDrop(name);
            out.add(new Notice(Notice.Kind.RARE_DROP, "Rare drop: " + name,
                    d.magicFind() > 0 ? "Magic Find " + d.magicFind() : ""));
        } else if (message instanceof DianaMessage.RitualInactive) {
            ritualDenied = true;
        }
        return out;
    }

    private void touch(long now) {
        if (sessionStart == 0) {
            sessionStart = now;
        }
        lastEventAt = now;
    }

    // ---- state ----

    /** Step of the current chain, or 0 when none is running. */
    public synchronized int chainStep(long now) {
        return chainRunning(now) ? chainStep : 0;
    }

    public synchronized int chainTotal(long now) {
        return chainRunning(now) ? chainTotal : 0;
    }

    private boolean chainRunning(long now) {
        return chainStep > 0 && now - lastDigAt < CHAIN_EXPIRE_MS;
    }

    /** True when the game said the ritual is not active and nothing has been dug since. */
    public synchronized boolean ritualDenied() {
        return ritualDenied;
    }

    /** A dig or drop happened within {@code windowMs}. */
    public synchronized boolean recentlyActive(long now, long windowMs) {
        return lastEventAt != 0 && now - lastEventAt <= windowMs;
    }

    public synchronized long sessionStart() {
        return sessionStart;
    }

    /** Burrows per hour of wall time since the first event, or -1 when there is too little data. */
    public synchronized double burrowsPerHour(long now) {
        if (sessionStart == 0 || session.burrows() < 2 || now - sessionStart < 60_000L) {
            return -1;
        }
        return session.burrows() * 3_600_000.0 / (now - sessionStart);
    }

    public synchronized DianaStats total() {
        return total;
    }

    public synchronized DianaStats session() {
        return session;
    }

    public synchronized void resetSession() {
        session.reset();
        sessionStart = 0;
        lastEventAt = 0;
        chainStep = 0;
        chainTotal = 0;
    }

    public synchronized void resetAll() {
        resetSession();
        total.reset();
    }

    public synchronized Profit profit(DianaStats stats, BazaarData bazaar) {
        double value = 0;
        int kinds = 0;
        long unpriced = 0;
        for (Map.Entry<String, Long> e : stats.drops().entrySet()) {
            var unit = DianaItems.unitValue(e.getKey(), bazaar);
            if (unit.isPresent()) {
                value += unit.get() * e.getValue();
                kinds++;
            } else {
                unpriced += e.getValue();
            }
        }
        return new Profit(stats.coins(), value, kinds, unpriced);
    }

    // ---- persistence (only the all-time total is saved) ----

    public synchronized JsonElement toJson() {
        JsonObject o = new JsonObject();
        o.add("total", total.toJson());
        return o;
    }

    public synchronized void fromJson(JsonElement element) {
        total.reset();
        if (element != null && element.isJsonObject() && element.getAsJsonObject().has("total")) {
            total.fromJson(element.getAsJsonObject().get("total"));
        }
    }
}
