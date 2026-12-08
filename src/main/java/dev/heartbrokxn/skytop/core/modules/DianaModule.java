package dev.heartbrokxn.skytop.core.modules;

import com.google.gson.JsonElement;
import dev.heartbrokxn.skytop.core.diana.BurrowMap;
import dev.heartbrokxn.skytop.core.diana.BurrowParticles;
import dev.heartbrokxn.skytop.core.diana.DianaCreature;
import dev.heartbrokxn.skytop.core.diana.DianaMessage;
import dev.heartbrokxn.skytop.core.diana.DianaMessages;
import dev.heartbrokxn.skytop.core.diana.DianaStats;
import dev.heartbrokxn.skytop.core.diana.DianaTracker;
import dev.heartbrokxn.skytop.core.diana.SphinxHelper;
import dev.heartbrokxn.skytop.core.event.Events;
import dev.heartbrokxn.skytop.core.hud.HudAnchor;
import dev.heartbrokxn.skytop.core.hud.HudElementSpec;
import dev.heartbrokxn.skytop.core.hud.HudElementState;
import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.platform.PlatformApi;
import dev.heartbrokxn.skytop.core.settings.BooleanSetting;
import dev.heartbrokxn.skytop.core.skyblock.MayorData;
import dev.heartbrokxn.skytop.core.util.Text;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Mythological Ritual (Diana) helper. Follows the hunt from chat messages (burrows dug, chain progress,
 * creatures, drops, coins), tells whether the ritual is active (election data) and a spade is in the hotbar,
 * and shows it on three independent HUD panels. Burrow particles are classified when something posts them
 * as {@link Events.ParticleEvent}; the current build has no particle source (see docs/DIANA.md).
 * Nothing here sends chat, clicks or answers for you.
 */
public final class DianaModule extends FeedModule<MayorData> {

    private static final long IDLE_MS = 5 * 60_000L;
    private static final int SPADE_CHECK_TICKS = 20;
    private static final List<String> SPADES = List.of("ancestral spade", "archaic spade", "deific spade");

    public final BooleanSetting assumeRitualActive = setting(new BooleanSetting("assumeRitualActive", "Assume ritual active",
            "Treat the Mythological Ritual as active even if the election data says otherwise or is missing.", false));
    public final BooleanSetting requireSpade = setting(new BooleanSetting("requireSpade", "Need a spade in hotbar",
            "Only count as hunting while an Ancestral, Archaic or Deific Spade is in your hotbar.", true));
    public final BooleanSetting alertRareMob = setting(new BooleanSetting("alertRareMob", "Alert: rare creature",
            "Notification when a Sphinx, Minos Inquisitor, King Minos or Manticore is dug out.", true));
    public final BooleanSetting alertRareDrop = setting(new BooleanSetting("alertRareDrop", "Alert: rare drop",
            "Notification for rare drops from creatures.", true));
    public final BooleanSetting alertChain = setting(new BooleanSetting("alertChain", "Alert: chain finished",
            "Notification when a burrow chain is finished.", false));
    public final BooleanSetting sphinxHelper = setting(new BooleanSetting("sphinxHelper", "Sphinx answer helper",
            "Tells you the answer to a Sphinx question in a notification. It never answers for you.", false));
    public final BooleanSetting showStatus = setting(new BooleanSetting("showStatus", "HUD: status and chain",
            "Ritual and spade state, chain step, burrows dug and burrows per hour.", true));
    public final BooleanSetting showTracker = setting(new BooleanSetting("showTracker", "HUD: creatures",
            "Creatures dug this session and how many since each rare one.", true));
    public final BooleanSetting showProfit = setting(new BooleanSetting("showProfit", "HUD: profit",
            "Coins and drop value this session (drop value needs the Bazaar module for prices).", true));
    public final BooleanSetting showBurrows = setting(new BooleanSetting("showBurrows", "HUD: nearby burrows",
            "Burrows found by particles. Needs a particle source, which this build does not have yet.", true));
    public final BooleanSetting hideWhenIdle = setting(new BooleanSetting("hideWhenIdle", "Hide panels when idle",
            "Show the panels only while hunting or for a few minutes after the last dig.", true));

    private final DianaTracker tracker = new DianaTracker();
    private final BurrowMap burrowMap = new BurrowMap();
    private final SphinxHelper sphinx = new SphinxHelper();
    private volatile boolean spadeInHotbar;
    private volatile boolean particlesSeen;

    public DianaModule() {
        super("diana", "Diana (Mythological Ritual)", "Tracks Griffin burrows, creatures, drops and profit during Diana.",
                Category.SKYBLOCK);
    }

    @Override protected String cacheName() { return "skyblock-election"; }
    @Override protected String endpoint() { return MayorModule.ENDPOINT; }
    @Override protected MayorData parse(String text) { return MayorData.parse(text); }
    @Override protected int refreshMinutes() { return 60; }
    @Override protected int maxBytes() { return 512 * 1024; }

    @Override
    protected void onEnable() {
        super.onEnable();
        spadeInHotbar = false;
        listen(Events.ChatEvent.class, e -> {
            if (!e.overlay() && shouldAct()) {
                onChat(e.text());
            }
        });
        listen(Events.TickEvent.class, e -> {
            if (e.tick() % SPADE_CHECK_TICKS == 0 && shouldAct()) {
                spadeInHotbar = hasSpade(ctx().platform().hotbarItemNames());
            }
        });
        listen(Events.ParticleEvent.class, e -> {
            if (shouldAct()) {
                onParticle(e);
            }
        });
    }

    @Override
    protected void onDisable() {
        super.onDisable();
        burrowMap.clear();
        spadeInHotbar = false;
    }

    // ---- input ----

    /** Package-visible so tests can feed lines without an event loop. */
    void onChat(String line) {
        long now = ctx().platform().nowMillis();
        if (sphinxHelper.on()) {
            sphinx.onChat(line).ifPresent(text -> ctx().notifications().info("Sphinx", text));
        }
        var parsed = DianaMessages.parse(line);
        if (parsed.isEmpty()) {
            return;
        }
        DianaMessage msg = parsed.get();
        List<DianaTracker.Notice> notices = tracker.apply(msg, now);
        if (msg instanceof DianaMessage.BurrowDug) {
            ctx().platform().playerPosition().ifPresent(p -> burrowMap.removeNearest(p.x(), p.y(), p.z(), 6.0));
        }
        for (DianaTracker.Notice n : notices) {
            switch (n.kind()) {
                case RARE_MOB -> {
                    if (alertRareMob.on()) {
                        ctx().notifications().success(n.title(), n.text());
                    }
                }
                case RARE_DROP -> {
                    if (alertRareDrop.on()) {
                        ctx().notifications().success(n.title(), n.text());
                    }
                }
                case CHAIN_DONE -> {
                    if (alertChain.on()) {
                        ctx().notifications().info(n.title(), n.text());
                    }
                }
            }
        }
        requestSave();
    }

    void onParticle(Events.ParticleEvent e) {
        BurrowParticles.classify(e).ifPresent(kind -> {
            particlesSeen = true;
            burrowMap.accept(kind, e.x(), e.y(), e.z(), ctx().platform().nowMillis());
        });
    }

    static boolean hasSpade(List<String> names) {
        for (String n : names) {
            String s = Text.stripFormatting(n).toLowerCase(Locale.ROOT);
            for (String spade : SPADES) {
                if (s.contains(spade)) {
                    return true;
                }
            }
        }
        return false;
    }

    // ---- state ----

    public DianaTracker tracker() {
        return tracker;
    }

    public BurrowMap burrowMap() {
        return burrowMap;
    }

    public boolean particlesSeen() {
        return particlesSeen;
    }

    public boolean spadeInHotbar() {
        return spadeInHotbar;
    }

    /** True when election data lists the Mythological Ritual (or Perkpocalypse) among the active perks. */
    public boolean ritualInData() {
        MayorData d = value().orElse(null);
        if (d == null) {
            return false;
        }
        return hasRitualPerk(d.mayor()) || (d.minister() != null && hasRitualPerk(d.minister()));
    }

    private static boolean hasRitualPerk(MayorData.Person p) {
        for (MayorData.Perk perk : p.perks()) {
            String n = perk.name().toLowerCase(Locale.ROOT);
            if (n.equals("mythological ritual") || n.equals("perkpocalypse")) {
                return true;
            }
        }
        return false;
    }

    /** Ritual state: the setting, then the game saying it is off, then election data, then recent digs. */
    public boolean ritualActive() {
        if (assumeRitualActive.on()) {
            return true;
        }
        if (tracker.ritualDenied()) {
            return false;
        }
        return ritualInData() || tracker.recentlyActive(ctx().platform().nowMillis(), IDLE_MS);
    }

    public boolean hunting() {
        return shouldAct() && ritualActive() && (!requireSpade.on() || spadeInHotbar);
    }

    // ---- persistence ----

    @Override
    public JsonElement dataToJson() {
        return tracker.toJson();
    }

    @Override
    public void dataFromJson(JsonElement element) {
        tracker.fromJson(element);
    }

    // ---- text output ----

    /** Lines for the command: session or all-time counters. */
    public List<String> statsLines(boolean allTime) {
        DianaStats s = allTime ? tracker.total() : tracker.session();
        List<String> out = new ArrayList<>();
        out.add((allTime ? "All-time" : "Session") + ": " + s.burrows() + " burrows, " + s.chains() + " chains finished");
        out.add("Creatures: " + s.totalMobs() + (s.unknownMobs() > 0 ? " (" + s.unknownMobs() + " unrecognised)" : ""));
        for (DianaCreature c : DianaCreature.values()) {
            if (s.mobs(c) > 0) {
                out.add(" - " + c.display() + ": " + s.mobs(c) + (c.rare() ? " (since last: " + s.since(c) + ")" : ""));
            }
        }
        DianaTracker.Profit p = tracker.profit(s, ctx().bazaar());
        out.add("Coins dug: " + Text.compactNumber(p.coins()));
        if (!s.drops().isEmpty()) {
            out.add("Drops: " + dropsText(s));
            out.add("Drop value: " + (p.pricedKinds() > 0 ? Text.compactNumber(p.itemValue()) : "no prices")
                    + (p.unpricedItems() > 0 ? " (" + p.unpricedItems() + " items without a Bazaar price)" : ""));
        }
        return out;
    }

    private static String dropsText(DianaStats s) {
        StringBuilder sb = new StringBuilder();
        s.drops().entrySet().stream().sorted(java.util.Map.Entry.<String, Long>comparingByValue().reversed()
                .thenComparing(java.util.Map.Entry.comparingByKey())).limit(8)
                .forEach(e -> sb.append(sb.length() > 0 ? ", " : "").append(e.getKey()).append(" x").append(e.getValue()));
        return sb.toString();
    }

    // ---- HUD ----

    @Override
    public List<HudElementSpec> hudElements() {
        return List.of(
                new HudElementSpec("diana", "Diana status", HudElementState.at(HudAnchor.MIDDLE_RIGHT, -4, -30),
                        () -> lines(0), List.of("Diana: hunting", "Chain: 2/4", "Burrows: 37 (112/h)"),
                        () -> isEnabled() && showStatus.on()),
                new HudElementSpec("dianamobs", "Diana creatures", HudElementState.at(HudAnchor.MIDDLE_RIGHT, -4, 20),
                        () -> lines(1), List.of("Creatures: 41", "Minotaur: 12", "Minos Inquisitor: 1 (since 38)"),
                        () -> isEnabled() && showTracker.on()),
                new HudElementSpec("dianaprofit", "Diana profit", HudElementState.at(HudAnchor.MIDDLE_RIGHT, -4, 80),
                        () -> lines(2), List.of("Diana profit", "Coins: 1.2M", "Drops: 3.4M (2 unpriced)"),
                        () -> isEnabled() && showProfit.on()),
                new HudElementSpec("dianaburrows", "Diana burrows", HudElementState.at(HudAnchor.MIDDLE_LEFT, 4, 40),
                        () -> lines(3), List.of("Burrows nearby", "Treasure 14m", "Mob 31m"),
                        () -> isEnabled() && showBurrows.on()));
    }

    private List<String> lines(int panel) {
        long now = ctx().platform().nowMillis();
        boolean active = hunting() || tracker.recentlyActive(now, IDLE_MS);
        if (hideWhenIdle.on() && !active) {
            return List.of();
        }
        return switch (panel) {
            case 0 -> statusLines(now);
            case 1 -> mobLines();
            case 2 -> profitLines();
            default -> burrowLines(now);
        };
    }

    private List<String> statusLines(long now) {
        List<String> out = new ArrayList<>();
        boolean hunting = hunting();
        out.add("§6Diana §7" + (hunting ? "§ahunting" : tracker.ritualDenied() ? "§critual off" : "§7idle"));
        if (requireSpade.on() && !spadeInHotbar) {
            out.add("§7No spade in hotbar");
        }
        int step = tracker.chainStep(now);
        out.add(step > 0 ? "Chain: §e" + step + "/" + tracker.chainTotal(now) : "§7Chain: none");
        DianaStats s = tracker.session();
        double perHour = tracker.burrowsPerHour(now);
        out.add("Burrows: §e" + s.burrows() + (perHour > 0 ? " §7(" + Math.round(perHour) + "/h)" : ""));
        return out;
    }

    private List<String> mobLines() {
        DianaStats s = tracker.session();
        if (s.totalMobs() == 0) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        out.add("§6Creatures §7(session): §e" + s.totalMobs());
        DianaCreature[] all = DianaCreature.values();
        Arrays.stream(all).filter(c -> s.mobs(c) > 0)
                .sorted(Comparator.comparing(DianaCreature::rare).reversed().thenComparing((DianaCreature c) -> -s.mobs(c)))
                .limit(8).forEach(c -> out.add((c.rare() ? "§c" : "§7") + c.display() + "§r: " + s.mobs(c)
                        + (c.rare() ? " §7(since " + s.since(c) + ")" : "")));
        return out;
    }

    private List<String> profitLines() {
        DianaStats s = tracker.session();
        if (s.coins() == 0 && s.drops().isEmpty()) {
            return List.of();
        }
        DianaTracker.Profit p = tracker.profit(s, ctx().bazaar());
        List<String> out = new ArrayList<>();
        out.add("§6Diana profit §7(session)");
        out.add("Coins: §6" + Text.compactNumber(p.coins()));
        if (!s.drops().isEmpty()) {
            out.add("Drops: " + (p.pricedKinds() > 0 ? "§6" + Text.compactNumber(p.itemValue()) : "§7no prices")
                    + (p.unpricedItems() > 0 ? " §7(" + p.unpricedItems() + " unpriced)" : ""));
            if (p.pricedKinds() > 0) {
                out.add("Total: §a" + Text.compactNumber(p.total()));
            }
        }
        return out;
    }

    private List<String> burrowLines(long now) {
        if (!particlesSeen) {
            return List.of();
        }
        var pos = ctx().platform().playerPosition();
        if (pos.isEmpty()) {
            return List.of();
        }
        var p = pos.get();
        List<BurrowMap.Burrow> near = burrowMap.burrows(now, p.x(), p.y(), p.z());
        if (near.isEmpty()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        out.add("§6Burrows nearby");
        for (int i = 0; i < Math.min(4, near.size()); i++) {
            var b = near.get(i);
            out.add(b.type().label() + " §7" + Math.round(b.distanceTo(p.x(), p.y(), p.z())) + "m");
        }
        return out;
    }
}
