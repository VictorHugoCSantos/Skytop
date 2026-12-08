package dev.heartbrokxn.skytop.core.modules;

import dev.heartbrokxn.skytop.core.hud.HudAnchor;
import dev.heartbrokxn.skytop.core.hud.HudElementSpec;
import dev.heartbrokxn.skytop.core.hud.HudElementState;
import dev.heartbrokxn.skytop.core.log.Log;
import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.module.Module;
import dev.heartbrokxn.skytop.core.settings.BooleanSetting;
import dev.heartbrokxn.skytop.core.settings.IntSetting;
import dev.heartbrokxn.skytop.core.settings.StringListSetting;
import dev.heartbrokxn.skytop.core.skyblock.BazaarData;
import dev.heartbrokxn.skytop.core.skyblock.FlipTracker;
import dev.heartbrokxn.skytop.core.util.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Shows live Bazaar prices of the items the player chose. Uses only the public Hypixel Bazaar
 * endpoint, which needs no API key, so there is no credential of any kind involved.
 */
public final class BazaarModule extends Module {

    public static final String ENDPOINT = "https://api.hypixel.net/v2/skyblock/bazaar";
    private static final Pattern ITEM_ID = Pattern.compile("[A-Z0-9_:]{2,64}");

    public final StringListSetting tracked = setting(new StringListSetting("tracked", "Tracked items",
            "Item IDs shown on the HUD, e.g. ENCHANTED_DIAMOND.", 12, 64,
            s -> s.toUpperCase(Locale.ROOT).replace(' ', '_'), s -> ITEM_ID.matcher(s).matches()));
    public final IntSetting refreshSeconds = setting(new IntSetting("refreshSeconds", "Refresh interval",
            "How often prices are downloaded (the API itself updates about every 10 seconds).",
            60, 30, 600, 10, "s"));
    public final BooleanSetting showSpread = setting(new BooleanSetting("showSpread", "Show spread",
            "Show the difference between instant buy and instant sell.", true));

    public final IntSetting sellTaxBasisPoints = setting(new IntSetting("sellTaxBasisPoints", "Sell tax",
            "Bazaar tax used for flip profit, in hundredths of a percent (125 = 1.25%).", 125, 0, 500, 5, ""));
    public final BooleanSetting showFlip = setting(new BooleanSetting("showFlip", "Show flip profit",
            "Show the flip profit panel (you record trades with /skytop bazaar flip).", true));

    private final FlipTracker flips = new FlipTracker();
    private volatile BazaarData data = BazaarData.empty();
    private volatile HudCache cache = new HudCache(null, List.of(), false, "", List.of());
    private volatile String lastError = "";
    private ScheduledFuture<?> task;

    public BazaarModule() {
        super("bazaar", "Bazaar", "Live Bazaar prices for the items you track.", Category.SKYBLOCK, false);
    }

    @Override
    protected void onEnable() {
        schedule();
        refreshSeconds.onChange(v -> schedule());
    }

    @Override
    protected void onDisable() {
        cancel();
    }

    private synchronized void schedule() {
        cancel();
        if (!isEnabled()) {
            return;
        }
        task = ctx().scheduler().scheduleWithFixedDelay(this::refreshSafely, 2, refreshSeconds.value(),
                TimeUnit.SECONDS);
    }

    private synchronized void cancel() {
        if (task != null) {
            task.cancel(false);
            task = null;
        }
    }

    private void refreshSafely() {
        try {
            if (tracked.get().isEmpty() || !shouldAct()) {
                return;
            }
            refreshNow();
        } catch (Throwable t) {
            lastError = "update failed";
            Log.warn("Bazaar update failed", t);
        }
    }

    /** Downloads and parses prices immediately. Called from the scheduler or the command. */
    public void refreshNow() throws java.io.IOException, InterruptedException {
        String body = ctx().http().getString(ENDPOINT);
        BazaarData parsed = BazaarData.parse(body);
        if (parsed.isEmpty()) {
            lastError = "unexpected response";
            return;
        }
        data = parsed;
        lastError = "";
    }

    public FlipTracker flips() {
        return flips;
    }

    @Override
    public com.google.gson.JsonElement dataToJson() {
        return flips.toJson();
    }

    @Override
    public void dataFromJson(com.google.gson.JsonElement element) {
        flips.fromJson(element);
    }

    public double taxPercent() {
        return sellTaxBasisPoints.value() / 100.0;
    }

    public BazaarData data() {
        return data;
    }

    public String lastError() {
        return lastError;
    }

    /** One formatted line for an item, or a message when it is not known. */
    public String describe(String itemId) {
        return data.find(itemId).map(p -> format(p, true))
                .orElse(Text.titleFromId(itemId) + ": no data");
    }

    private String format(BazaarData.Product p, boolean spread) {
        String line = Text.titleFromId(p.id()) + ": §a" + Text.compactNumber(p.instantBuy())
                + "§r / §e" + Text.compactNumber(p.instantSell());
        if (spread && showSpread.on()) {
            line += " §7(" + String.format(Locale.ROOT, "%.1f", p.spreadPercent()) + "%)";
        }
        return line;
    }

    @Override
    public List<HudElementSpec> hudElements() {
        return List.of(
                new HudElementSpec("bazaar", "Bazaar prices",
                        HudElementState.at(HudAnchor.TOP_RIGHT, -4, 4), this::hudLines,
                        List.of("Bazaar (buy / sell)", "Enchanted Diamond: 1.6K / 1.5K (6.2%)", "Booster Cookie: 4.1M / 3.9M (4.9%)"),
                        this::isEnabled),
                new HudElementSpec("bazaarflip", "Flip profit",
                        HudElementState.at(HudAnchor.TOP_RIGHT, -4, 60), this::flipLines,
                        List.of("Flip profit", "Session: +1.2M (5 sales)", "Held: 3 items, 4.4M"),
                        () -> isEnabled() && showFlip.on()));
    }

    /** Everything the price panel depends on; lines are rebuilt only when one of these changes. */
    private record HudCache(BazaarData snapshot, List<String> items, boolean spread, String error, List<String> lines) {}

    private List<String> hudLines() {
        List<String> items = tracked.get();
        if (items.isEmpty()) {
            return List.of();
        }
        BazaarData snapshot = data;
        String error = lastError;
        boolean spread = showSpread.on();
        HudCache c = cache;
        if (c.snapshot() == snapshot && c.spread() == spread && c.error().equals(error) && c.items().equals(items)) {
            return c.lines();
        }
        List<String> lines = new ArrayList<>();
        lines.add("§6Bazaar §7(buy / sell)");
        if (snapshot.isEmpty()) {
            lines.add(error.isEmpty() ? "§7loading..." : "§c" + error);
        } else {
            for (String id : items) {
                lines.add(snapshot.find(id).map(p -> format(p, true)).orElse("§7" + Text.titleFromId(id) + ": unknown"));
            }
        }
        List<String> frozen = List.copyOf(lines);
        cache = new HudCache(snapshot, List.copyOf(items), spread, error, frozen);
        return frozen;
    }

    private List<String> flipLines() {
        if (flips.sessionSales() == 0 && flips.heldItems() == 0) {
            return List.of();
        }
        double p = flips.sessionProfit();
        List<String> lines = new ArrayList<>();
        lines.add("§6Flip profit");
        lines.add("Session: " + (p >= 0 ? "§a+" : "§c") + Text.compactNumber(p) + " §7(" + flips.sessionSales() + " sales)");
        if (flips.heldItems() > 0) {
            lines.add("§7Held: " + flips.heldItems() + " items, " + Text.compactNumber(flips.investedCost()));
        }
        return lines;
    }
}
