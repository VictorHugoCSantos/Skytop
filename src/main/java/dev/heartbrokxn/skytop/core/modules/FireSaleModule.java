package dev.heartbrokxn.skytop.core.modules;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.settings.BooleanSetting;
import dev.heartbrokxn.skytop.core.settings.IntSetting;
import dev.heartbrokxn.skytop.core.skyblock.FireSaleData;
import dev.heartbrokxn.skytop.core.util.Text;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Fire Sale alerts from the public firesales endpoint. Each sale is announced at most once when it first
 * appears and once when it starts; what was announced is saved, so a restart does not repeat alerts.
 */
public final class FireSaleModule extends FeedModule<FireSaleData> {

    public static final String ENDPOINT = "https://api.hypixel.net/v2/skyblock/firesales";
    private static final int MAX_REMEMBERED = 200;

    public final IntSetting refreshMinutes = setting(new IntSetting("refreshMinutes", "Refresh interval",
            "How old the saved Fire Sale data may get before it is downloaded again.", 10, 5, 120, 5, "min"));
    public final BooleanSetting notifyNew = setting(new BooleanSetting("notifyNew", "Alert when announced",
            "Notify once when a new Fire Sale shows up.", true));
    public final BooleanSetting notifyStart = setting(new BooleanSetting("notifyStart", "Alert when it starts",
            "Notify once when a Fire Sale begins.", true));

    private final Set<String> announced = new LinkedHashSet<>();
    private final Set<String> started = new LinkedHashSet<>();

    public FireSaleModule() {
        super("firesale", "Fire Sale alerts", "Notifies you about SkyBlock Fire Sales.", Category.NOTIFICATIONS);
    }

    @Override protected String cacheName() { return "skyblock-firesales"; }
    @Override protected String endpoint() { return ENDPOINT; }
    @Override protected FireSaleData parse(String text) { return FireSaleData.parse(text); }
    @Override protected int refreshMinutes() { return refreshMinutes.value(); }
    @Override protected int maxBytes() { return 256 * 1024; }

    @Override
    protected synchronized void onPass(FireSaleData data) {
        long now = ctx().platform().nowMillis();
        boolean changed = false;
        for (FireSaleData.Sale s : data.sales()) {
            FireSaleData.State state = s.stateAt(now);
            if (state == FireSaleData.State.ENDED) {
                continue;
            }
            if (announced.add(s.key())) {
                changed = true;
                if (notifyNew.on() && state == FireSaleData.State.UPCOMING) {
                    ctx().notifications().info("Fire Sale announced", describe(s, now));
                }
            }
            if (state == FireSaleData.State.ACTIVE && started.add(s.key())) {
                changed = true;
                if (notifyStart.on()) {
                    ctx().notifications().success("Fire Sale started", describe(s, now));
                }
            }
        }
        if (changed) {
            trim(announced);
            trim(started);
            requestSave();
        }
    }

    private static void trim(Set<String> set) {
        while (set.size() > MAX_REMEMBERED) {
            set.remove(set.iterator().next());
        }
    }

    static String describe(FireSaleData.Sale s, long now) {
        String when = s.stateAt(now) == FireSaleData.State.UPCOMING
                ? "starts in " + Text.duration(s.start() - now)
                : "ends in " + Text.duration(s.end() - now);
        return Text.titleFromId(s.itemId()) + ": " + s.amount() + " for " + s.price() + " gems, " + when + ".";
    }

    /** Lines for commands and the dashboard: upcoming and active sales only. */
    public List<String> lines() {
        FireSaleData d = value().orElse(null);
        if (d == null) {
            return List.of(status().message());
        }
        long now = ctx().platform().nowMillis();
        List<String> out = new ArrayList<>();
        for (FireSaleData.Sale s : d.sales()) {
            FireSaleData.State st = s.stateAt(now);
            if (st != FireSaleData.State.ENDED) {
                out.add((st == FireSaleData.State.ACTIVE ? "ACTIVE " : "UPCOMING ") + describe(s, now));
            }
        }
        if (out.isEmpty()) {
            out.add("No Fire Sales right now.");
        }
        return out;
    }

    @Override
    public synchronized JsonElement dataToJson() {
        JsonObject o = new JsonObject();
        o.add("announced", toArray(announced));
        o.add("started", toArray(started));
        return o;
    }

    @Override
    public synchronized void dataFromJson(JsonElement element) {
        announced.clear();
        started.clear();
        if (element == null || !element.isJsonObject()) {
            return;
        }
        fill(element.getAsJsonObject(), "announced", announced);
        fill(element.getAsJsonObject(), "started", started);
    }

    private static JsonArray toArray(Set<String> set) {
        JsonArray a = new JsonArray();
        set.forEach(a::add);
        return a;
    }

    private static void fill(JsonObject o, String key, Set<String> into) {
        try {
            for (JsonElement e : o.getAsJsonArray(key)) {
                String v = e.getAsString();
                if (v.length() <= 140 && into.size() < MAX_REMEMBERED) {
                    into.add(v);
                }
            }
        } catch (RuntimeException ignored) {
            into.clear();
        }
    }
}
