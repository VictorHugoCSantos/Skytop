package dev.heartbrokxn.skytop.platform.command;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.hud.HudElementSpec;
import dev.heartbrokxn.skytop.core.module.Module;
import dev.heartbrokxn.skytop.core.net.SecureHttp;
import dev.heartbrokxn.skytop.core.platform.PlatformApi;
import dev.heartbrokxn.skytop.core.security.Integrity;
import dev.heartbrokxn.skytop.core.settings.Setting;
import dev.heartbrokxn.skytop.core.settings.SettingParser;
import dev.heartbrokxn.skytop.core.settings.StringListSetting;
import dev.heartbrokxn.skytop.core.shortcut.ShortcutManager;
import dev.heartbrokxn.skytop.core.skyblock.SlayerTracker;
import dev.heartbrokxn.skytop.core.skyblock.WaypointStore;
import dev.heartbrokxn.skytop.core.util.Text;
import dev.heartbrokxn.skytop.platform.SkytopClient;
import dev.heartbrokxn.skytop.platform.screen.DashboardScreen;
import dev.heartbrokxn.skytop.platform.screen.HudEditorScreen;
import dev.heartbrokxn.skytop.platform.screen.ItemBrowserScreen;
import dev.heartbrokxn.skytop.platform.screen.MenuScreen;
import dev.heartbrokxn.skytop.platform.screen.ShortcutScreen;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Registers {@code /skytop} (and, only when the player turned it on, {@code /pv}).
 * Skytop registers exactly these client commands. It never changes, wraps or hides any other command.
 */
public final class SkytopCommands {

    private static final String PREFIX = "§6[Skytop]§r ";

    private final SkytopCore core;

    private SkytopCommands(SkytopCore core) {
        this.core = core;
    }

    public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher, SkytopCore core) {
        SkytopCommands c = new SkytopCommands(core);
        dispatcher.register(c.root());
        if (core.profileViewer().takeOverPv.on()) {
            dispatcher.register(ClientCommands.literal("pv")
                    .then(ClientCommands.argument("player", StringArgumentType.word())
                            .executes(ctx -> c.pv(ctx, StringArgumentType.getString(ctx, "player"))))
                    .executes(ctx -> c.say(ctx, "Usage: /pv <player>")));
        }
    }

    // ---- output helpers ----

    private int say(CommandContext<FabricClientCommandSource> ctx, String message) {
        ctx.getSource().sendFeedback(Component.literal(PREFIX + message));
        return 1;
    }

    private int plain(CommandContext<FabricClientCommandSource> ctx, String message) {
        ctx.getSource().sendFeedback(Component.literal(message));
        return 1;
    }

    private int fail(CommandContext<FabricClientCommandSource> ctx, String message) {
        ctx.getSource().sendError(Component.literal(message));
        return 0;
    }

    private static CompletableFuture<Suggestions> suggest(SuggestionsBuilder b, Iterable<String> values) {
        String typed = b.getRemaining().toLowerCase(Locale.ROOT);
        for (String v : values) {
            if (v.toLowerCase(Locale.ROOT).startsWith(typed)) {
                b.suggest(v);
            }
        }
        return b.buildFuture();
    }

    private List<String> moduleIds() {
        return core.modules().ids();
    }

    private List<String> settingKeys(String moduleId) {
        List<String> keys = new ArrayList<>();
        core.modules().find(moduleId).ifPresent(m -> m.settings().forEach(s -> keys.add(s.key())));
        return keys;
    }

    private void openNextTick(java.util.function.Supplier<net.minecraft.client.gui.screens.Screen> screen) {
        SkytopClient.openScreenNextTick(screen);
    }

    // ---- command tree ----

    private LiteralArgumentBuilder<FabricClientCommandSource> root() {
        return ClientCommands.literal("skytop")
                .executes(this::help)
                .then(ClientCommands.literal("help").executes(this::help))
                .then(ClientCommands.literal("gui").executes(ctx -> {
                    openNextTick(() -> new MenuScreen(core));
                    return 1;
                }))
                .then(ClientCommands.literal("dashboard").executes(ctx -> {
                    openNextTick(() -> new DashboardScreen(core, null));
                    return 1;
                }))
                .then(ClientCommands.literal("items").executes(ctx -> {
                    openNextTick(() -> new ItemBrowserScreen(core, null));
                    return 1;
                }))
                .then(ClientCommands.literal("mayor").executes(ctx -> feedLines(ctx, "Mayor", core.mayor().isEnabled(),
                        "mayor", core.mayor().lines())))
                .then(ClientCommands.literal("firesale").executes(ctx -> feedLines(ctx, "Fire Sales",
                        core.fireSale().isEnabled(), "firesale", core.fireSale().lines())))
                .then(dianaCommand())
                .then(ClientCommands.literal("orders").executes(this::ordersStatus)
                        .then(ClientCommands.literal("samples").executes(this::ordersSamples))
                        .then(ClientCommands.literal("clear").executes(ctx -> {
                            core.bazaarOrders().clearSamples();
                            return say(ctx, "Recorded Bazaar chat samples deleted.");
                        })))
                .then(cacheCommand())
                .then(ClientCommands.literal("version").executes(ctx -> say(ctx,
                        "Skytop " + SkytopCore.VERSION + " by Heartbrokxn (beta: please report problems).")))
                .then(ClientCommands.literal("modules").executes(this::listModules))
                .then(moduleCommand())
                .then(getCommand())
                .then(setCommand())
                .then(listCommand())
                .then(hudCommand())
                .then(bazaarCommand())
                .then(slayerCommand())
                .then(waypointCommand())
                .then(shortcutCommand())
                .then(ClientCommands.literal("pv")
                        .then(ClientCommands.argument("player", StringArgumentType.word())
                                .executes(ctx -> pv(ctx, StringArgumentType.getString(ctx, "player")))))
                .then(configCommand())
                .then(ClientCommands.literal("update").executes(this::updateCheck))
                .then(ClientCommands.literal("verify").executes(this::verifyJar))
                .then(ClientCommands.literal("doctor").executes(this::doctor))
                .then(ClientCommands.literal("security").executes(this::security));
    }

    private int feedLines(CommandContext<FabricClientCommandSource> ctx, String title, boolean enabled, String moduleId,
                          List<String> lines) {
        if (!enabled) {
            return fail(ctx, title + " is off. Turn it on with /skytop module " + moduleId + " on.");
        }
        say(ctx, title + ":");
        for (String l : lines) {
            plain(ctx, " §8•§r " + l);
        }
        return 1;
    }

    private int ordersStatus(CommandContext<FabricClientCommandSource> ctx) {
        say(ctx, "Bazaar order detection: " + core.bazaarOrders().statusLine());
        if (!core.bazaarOrders().isEnabled()) {
            plain(ctx, " §8•§r module is off (/skytop module bazaarorders on)");
        }
        core.bazaarOrders().lastEvent().ifPresent(e -> plain(ctx, " §8•§r last: " + e.kind() + " " + e.itemName()));
        return 1;
    }

    private int ordersSamples(CommandContext<FabricClientCommandSource> ctx) {
        List<String> samples = core.bazaarOrders().samples();
        say(ctx, samples.size() + " recorded line(s) (stored only on this computer):");
        int from = Math.max(0, samples.size() - 10);
        for (int i = from; i < samples.size(); i++) {
            plain(ctx, " §8•§r §7" + samples.get(i));
        }
        return 1;
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> dianaCommand() {
        return ClientCommands.literal("diana")
                .executes(ctx -> dianaLines(ctx, false))
                .then(ClientCommands.literal("total").executes(ctx -> dianaLines(ctx, true)))
                .then(ClientCommands.literal("reset")
                        .then(ClientCommands.literal("session").executes(ctx -> {
                            core.diana().tracker().resetSession();
                            return say(ctx, "Diana session statistics reset.");
                        }))
                        .then(ClientCommands.literal("all").executes(ctx -> {
                            core.diana().tracker().resetAll();
                            core.requestSave();
                            return say(ctx, "All Diana statistics reset.");
                        })));
    }

    private int dianaLines(CommandContext<FabricClientCommandSource> ctx, boolean allTime) {
        if (!core.diana().isEnabled()) {
            return fail(ctx, "Diana is off. Turn it on with /skytop module diana on.");
        }
        say(ctx, "Diana " + (core.diana().hunting() ? "§ahunting" : "§7not hunting")
                + "§r (ritual " + (core.diana().ritualActive() ? "active" : "not active")
                + ", spade " + (core.diana().spadeInHotbar() ? "in hotbar" : "not found") + ")");
        for (String l : core.diana().statsLines(allTime)) {
            plain(ctx, " §8•§r " + l);
        }
        return 1;
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> cacheCommand() {
        return ClientCommands.literal("cache")
                .executes(ctx -> {
                    var list = core.cache().list();
                    say(ctx, "Cached data (" + core.cache().directory() + "):");
                    if (list.isEmpty()) {
                        plain(ctx, " §8•§r nothing stored yet");
                    }
                    long now = core.platformNow();
                    for (var info : list) {
                        plain(ctx, " §8•§r " + info.name() + " §7" + Text.compactNumber(info.bytes()) + " bytes, "
                                + Text.duration(Math.max(0, now - info.savedAt())) + " old");
                    }
                    return 1;
                })
                .then(ClientCommands.literal("refresh").executes(ctx -> {
                    java.util.concurrent.CompletableFuture.runAsync(() -> {
                        if (core.itemBrowser().isEnabled() || core.itemValidation().isEnabled()) {
                            core.items().refreshNow();
                        }
                        core.mayor().tick(true);
                        core.fireSale().tick(true);
                    });
                    return say(ctx, "Refreshing data for the modules that are on...");
                }))
                .then(ClientCommands.literal("clear").executes(ctx -> say(ctx,
                        "Deleted " + core.cache().clear() + " cached file(s). They are downloaded again when needed.")));
    }

    private int help(CommandContext<FabricClientCommandSource> ctx) {
        say(ctx, "Skytop " + SkytopCore.VERSION + " commands:");
        String[] lines = {
                "/skytop gui §7- open the menu",
                "/skytop modules §7- list modules; /skytop module <id> on|off|toggle",
                "/skytop get|set <module> [setting] [value]",
                "/skytop list <module> <setting> add|remove <value>",
                "/skytop hud edit|layouts|layout <name>|new <name>|delete <name>|reset [element]|toggle <element>",
                "/skytop dashboard | items §7- overview page and the item browser",
                "/skytop mayor | firesale §7- current mayor / Fire Sales (modules must be on)",
                "/skytop diana [total|reset session|reset all] §7- Diana hunt statistics",
                "/skytop orders [samples|clear] §7- Bazaar order detection status",
                "/skytop cache [refresh|clear] §7- downloaded data stored on disk",
                "/skytop bazaar [refresh|price <item>|add <item>|remove <item>|flip ...]",
                "/skytop slayer [reset]",
                "/skytop waypoint set <name> [x y z] | remove <name> | list | clear",
                "/skytop shortcut list | add <name> <key> <command> | remove <name>",
                "/skytop pv <player> §7- link to a public profile page",
                "/skytop config reload | reset | backups | restore <file>",
                "/skytop doctor §7- diagnostics; /skytop security §7- what Skytop does and does not touch"};
        for (String l : lines) {
            plain(ctx, " §8•§r " + l);
        }
        return 1;
    }

    // ---- modules and settings ----

    private int listModules(CommandContext<FabricClientCommandSource> ctx) {
        say(ctx, "Modules:");
        for (Module m : core.modules().all()) {
            String state = m.isAlwaysOn() ? "§7always on" : (m.isEnabled() ? "§aon" : "§coff");
            plain(ctx, " §8•§r " + m.id() + " §7(" + m.name() + ")§r " + state);
        }
        return 1;
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> moduleCommand() {
        return ClientCommands.literal("module")
                .then(ClientCommands.argument("id", StringArgumentType.word())
                        .suggests((ctx, b) -> suggest(b, moduleIds()))
                        .executes(ctx -> moduleState(ctx, StringArgumentType.getString(ctx, "id"), "status"))
                        .then(ClientCommands.literal("on").executes(ctx -> moduleState(ctx, StringArgumentType.getString(ctx, "id"), "on")))
                        .then(ClientCommands.literal("off").executes(ctx -> moduleState(ctx, StringArgumentType.getString(ctx, "id"), "off")))
                        .then(ClientCommands.literal("toggle").executes(ctx -> moduleState(ctx, StringArgumentType.getString(ctx, "id"), "toggle"))));
    }

    private int moduleState(CommandContext<FabricClientCommandSource> ctx, String id, String action) {
        Optional<Module> found = core.modules().find(id);
        if (found.isEmpty()) {
            return fail(ctx, "Unknown module '" + id + "'. Try /skytop modules.");
        }
        Module m = found.get();
        if (!action.equals("status")) {
            if (m.isAlwaysOn()) {
                return fail(ctx, m.name() + " cannot be switched off.");
            }
            boolean target = action.equals("toggle") ? !m.isEnabled() : action.equals("on");
            core.modules().setEnabled(m.id(), target);
        }
        return say(ctx, m.name() + " is " + (m.isEnabled() ? "§aon" : "§coff") + "§r.");
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> getCommand() {
        return ClientCommands.literal("get")
                .then(ClientCommands.argument("module", StringArgumentType.word())
                        .suggests((ctx, b) -> suggest(b, moduleIds()))
                        .executes(ctx -> showSettings(ctx, StringArgumentType.getString(ctx, "module"), null))
                        .then(ClientCommands.argument("key", StringArgumentType.word())
                                .suggests((ctx, b) -> suggest(b, settingKeys(StringArgumentType.getString(ctx, "module"))))
                                .executes(ctx -> showSettings(ctx, StringArgumentType.getString(ctx, "module"),
                                        StringArgumentType.getString(ctx, "key")))));
    }

    private int showSettings(CommandContext<FabricClientCommandSource> ctx, String moduleId, String key) {
        Optional<Module> found = core.modules().find(moduleId);
        if (found.isEmpty()) {
            return fail(ctx, "Unknown module '" + moduleId + "'.");
        }
        Module m = found.get();
        say(ctx, m.name() + " settings:");
        boolean any = false;
        for (Setting<?> s : m.settings()) {
            if (key != null && !s.key().equalsIgnoreCase(key)) {
                continue;
            }
            any = true;
            plain(ctx, " §8•§r " + s.key() + " = §e" + SettingParser.display(s)
                    + " §7[" + SettingParser.hint(s) + "] " + s.description());
        }
        return any ? 1 : fail(ctx, "No setting '" + key + "' in " + m.id() + ".");
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> setCommand() {
        return ClientCommands.literal("set")
                .then(ClientCommands.argument("module", StringArgumentType.word())
                        .suggests((ctx, b) -> suggest(b, moduleIds()))
                        .then(ClientCommands.argument("key", StringArgumentType.word())
                                .suggests((ctx, b) -> suggest(b, settingKeys(StringArgumentType.getString(ctx, "module"))))
                                .then(ClientCommands.argument("value", StringArgumentType.greedyString())
                                        .executes(ctx -> setValue(ctx, StringArgumentType.getString(ctx, "module"),
                                                StringArgumentType.getString(ctx, "key"),
                                                StringArgumentType.getString(ctx, "value"))))));
    }

    private Optional<Setting<?>> findSetting(String moduleId, String key) {
        return core.modules().find(moduleId).flatMap(m -> {
            for (Setting<?> s : m.settings()) {
                if (s.key().equalsIgnoreCase(key)) {
                    return Optional.<Setting<?>>of(s);
                }
            }
            return Optional.<Setting<?>>empty();
        });
    }

    private int setValue(CommandContext<FabricClientCommandSource> ctx, String moduleId, String key, String value) {
        Optional<Setting<?>> s = findSetting(moduleId, key);
        if (s.isEmpty()) {
            return fail(ctx, "Unknown setting. Try /skytop get " + moduleId + ".");
        }
        String error = SettingParser.apply(s.get(), value);
        if (error != null) {
            return fail(ctx, error);
        }
        return say(ctx, s.get().label() + " = §e" + SettingParser.display(s.get()));
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> listCommand() {
        return ClientCommands.literal("list")
                .then(ClientCommands.argument("module", StringArgumentType.word())
                        .suggests((ctx, b) -> suggest(b, moduleIds()))
                        .then(ClientCommands.argument("key", StringArgumentType.word())
                                .suggests((ctx, b) -> suggest(b, settingKeys(StringArgumentType.getString(ctx, "module"))))
                                .then(ClientCommands.literal("add")
                                        .then(ClientCommands.argument("value", StringArgumentType.greedyString())
                                                .executes(ctx -> listEdit(ctx, true))))
                                .then(ClientCommands.literal("remove")
                                        .then(ClientCommands.argument("value", StringArgumentType.greedyString())
                                                .executes(ctx -> listEdit(ctx, false))))));
    }

    private int listEdit(CommandContext<FabricClientCommandSource> ctx, boolean add) {
        String moduleId = StringArgumentType.getString(ctx, "module");
        String key = StringArgumentType.getString(ctx, "key");
        String value = StringArgumentType.getString(ctx, "value");
        Optional<Setting<?>> s = findSetting(moduleId, key);
        if (s.isEmpty() || !(s.get() instanceof StringListSetting list)) {
            return fail(ctx, "That setting is not a list.");
        }
        boolean done = add ? list.add(value) : list.remove(value);
        if (!done) {
            return fail(ctx, add ? "Not added: invalid, already present, or the list is full."
                    : "That entry is not in the list.");
        }
        return say(ctx, list.label() + ": " + SettingParser.display(list));
    }

    // ---- HUD ----

    private LiteralArgumentBuilder<FabricClientCommandSource> hudCommand() {
        List<String> elementIds = new ArrayList<>();
        for (HudElementSpec spec : core.layouts().specs()) {
            elementIds.add(spec.id());
        }
        return ClientCommands.literal("hud")
                .then(ClientCommands.literal("edit").executes(ctx -> {
                    openNextTick(() -> new HudEditorScreen(core, null));
                    return 1;
                }))
                .then(ClientCommands.literal("layouts").executes(ctx -> {
                    say(ctx, "Layouts: " + String.join(", ", core.layouts().describe()));
                    return 1;
                }))
                .then(ClientCommands.literal("layout")
                        .then(ClientCommands.argument("name", StringArgumentType.greedyString())
                                .suggests((ctx, b) -> suggest(b, core.layouts().layoutNames()))
                                .executes(ctx -> layoutResult(ctx, core.layouts().switchTo(
                                        StringArgumentType.getString(ctx, "name")), "Layout switched."))))
                .then(ClientCommands.literal("new")
                        .then(ClientCommands.argument("name", StringArgumentType.greedyString())
                                .executes(ctx -> layoutResult(ctx, core.layouts().create(
                                        StringArgumentType.getString(ctx, "name")), "Layout created from the current one."))))
                .then(ClientCommands.literal("delete")
                        .then(ClientCommands.argument("name", StringArgumentType.greedyString())
                                .suggests((ctx, b) -> suggest(b, core.layouts().layoutNames()))
                                .executes(ctx -> layoutResult(ctx, core.layouts().delete(
                                        StringArgumentType.getString(ctx, "name")), "Layout deleted."))))
                .then(ClientCommands.literal("reset")
                        .executes(ctx -> {
                            core.layouts().resetActiveLayout();
                            return say(ctx, "Active layout reset to defaults.");
                        })
                        .then(ClientCommands.argument("element", StringArgumentType.word())
                                .suggests((ctx, b) -> suggest(b, elementIds))
                                .executes(ctx -> {
                                    String id = StringArgumentType.getString(ctx, "element");
                                    if (core.layouts().spec(id).isEmpty()) {
                                        return fail(ctx, "Unknown HUD element '" + id + "'.");
                                    }
                                    core.layouts().resetElement(id);
                                    return say(ctx, "Element reset.");
                                })))
                .then(ClientCommands.literal("toggle")
                        .then(ClientCommands.argument("element", StringArgumentType.word())
                                .suggests((ctx, b) -> suggest(b, elementIds))
                                .executes(ctx -> {
                                    String id = StringArgumentType.getString(ctx, "element");
                                    if (core.layouts().spec(id).isEmpty()) {
                                        return fail(ctx, "Unknown HUD element '" + id + "'.");
                                    }
                                    var st = core.layouts().state(id);
                                    st.setEnabled(!st.isEnabled());
                                    core.layouts().changed();
                                    return say(ctx, id + " is now " + (st.isEnabled() ? "§avisible" : "§chidden"));
                                })));
    }

    private int layoutResult(CommandContext<FabricClientCommandSource> ctx, String error, String success) {
        return error == null ? say(ctx, success) : fail(ctx, error);
    }

    // ---- SkyBlock modules ----

    private LiteralArgumentBuilder<FabricClientCommandSource> bazaarCommand() {
        return ClientCommands.literal("bazaar")
                .executes(ctx -> {
                    var tracked = core.bazaar().tracked.get();
                    if (tracked.isEmpty()) {
                        return say(ctx, "No tracked items. Use /skytop bazaar add <item>, e.g. ENCHANTED_DIAMOND.");
                    }
                    say(ctx, "Bazaar §7(instant buy / instant sell)§r:");
                    for (String id : tracked) {
                        plain(ctx, " §8•§r " + core.bazaar().describe(id));
                    }
                    return 1;
                })
                .then(ClientCommands.literal("refresh").executes(ctx -> {
                    say(ctx, "Downloading Bazaar prices...");
                    core.scheduler().execute(() -> {
                        String result;
                        try {
                            core.bazaar().refreshNow();
                            result = core.bazaar().lastError().isEmpty()
                                    ? "Bazaar updated (" + core.bazaar().data().size() + " products)."
                                    : "Bazaar update failed: " + core.bazaar().lastError();
                        } catch (SecureHttp.BlockedException e) {
                            result = "Blocked by Skytop's network allowlist.";
                        } catch (IOException e) {
                            result = "Could not reach the Bazaar API.";
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            result = "Interrupted.";
                        }
                        core.platform().sendClientMessage(PlatformApi.ChatLine.plain(PREFIX + result));
                    });
                    return 1;
                }))
                .then(flipCommand())
                .then(ClientCommands.literal("price")
                        .then(ClientCommands.argument("item", StringArgumentType.greedyString())
                                .executes(ctx -> plain(ctx, core.bazaar().describe(StringArgumentType.getString(ctx, "item"))))))
                .then(ClientCommands.literal("add")
                        .then(ClientCommands.argument("item", StringArgumentType.greedyString())
                                .executes(ctx -> bazaarList(ctx, true))))
                .then(ClientCommands.literal("remove")
                        .then(ClientCommands.argument("item", StringArgumentType.greedyString())
                                .suggests((ctx, b) -> suggest(b, core.bazaar().tracked.get()))
                                .executes(ctx -> bazaarList(ctx, false))));
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> flipCommand() {
        return ClientCommands.literal("flip")
                .executes(this::flipStatus)
                .then(ClientCommands.literal("buy").then(flipArgs(true)))
                .then(ClientCommands.literal("sell").then(flipArgs(false)))
                .then(ClientCommands.literal("reset")
                        .then(ClientCommands.literal("session").executes(ctx -> {
                            core.bazaar().flips().resetSession();
                            return say(ctx, "Flip session reset.");
                        }))
                        .then(ClientCommands.literal("all")
                                .executes(ctx -> say(ctx, "§eThis forgets everything the flip tracker recorded, including "
                                        + "held items. Run §f/skytop bazaar flip reset all confirm§e to continue."))
                                .then(ClientCommands.literal("confirm").executes(ctx -> {
                                    core.bazaar().flips().resetAll();
                                    core.requestSave();
                                    return say(ctx, "Flip tracker cleared.");
                                }))));
    }

    private com.mojang.brigadier.builder.RequiredArgumentBuilder<FabricClientCommandSource, String> flipArgs(boolean buy) {
        return ClientCommands.argument("item", StringArgumentType.word())
                .then(ClientCommands.argument("quantity", StringArgumentType.word())
                        .then(ClientCommands.argument("price", StringArgumentType.word())
                                .executes(ctx -> flipTrade(ctx, buy))));
    }

    private int flipTrade(CommandContext<FabricClientCommandSource> ctx, boolean buy) {
        String item = StringArgumentType.getString(ctx, "item");
        double qty = Text.parseCompact(StringArgumentType.getString(ctx, "quantity"));
        double price = Text.parseCompact(StringArgumentType.getString(ctx, "price"));
        if (Double.isNaN(qty) || qty != Math.floor(qty) || Double.isNaN(price)) {
            return fail(ctx, "Use plain or short numbers, e.g. 160 or 1.5k for quantity and 1250 or 1.2m for the unit price.");
        }
        var flips = core.bazaar().flips();
        var result = buy ? flips.buy(item, (long) qty, price)
                : flips.sell(item, (long) qty, price, core.bazaar().taxPercent());
        if (!result.ok()) {
            return fail(ctx, result.message());
        }
        core.requestSave();
        if (buy) {
            return say(ctx, result.message() + " at " + Text.compactNumber(price) + " each.");
        }
        double p = result.profit();
        return say(ctx, result.message() + ": " + (p >= 0 ? "§a+" : "§c") + Text.compactNumber(p) + "§r after tax.");
    }

    private int flipStatus(CommandContext<FabricClientCommandSource> ctx) {
        var f = core.bazaar().flips();
        say(ctx, "Flip tracker §7(you record trades by hand; nothing is detected automatically)§r:");
        plain(ctx, " §8•§r session profit: " + Text.compactNumber(f.sessionProfit()) + " in " + f.sessionSales() + " sales");
        plain(ctx, " §8•§r all-time profit: " + Text.compactNumber(f.allTimeProfit()));
        plain(ctx, " §8•§r held: " + f.heldItems() + " items worth " + Text.compactNumber(f.investedCost()) + " at cost");
        plain(ctx, " §8•§r use: /skytop bazaar flip buy|sell <item> <qty> <unit price>");
        return 1;
    }

    private int bazaarList(CommandContext<FabricClientCommandSource> ctx, boolean add) {
        String item = StringArgumentType.getString(ctx, "item");
        if (add) {
            var validation = core.itemValidation();
            var problem = validation.problem(item, core.bazaar().data());
            if (problem.isPresent() && validation.rejectUnknown.on()) {
                return fail(ctx, problem.get());
            }
            problem.ifPresent(msg -> plain(ctx, "§e" + msg + " §7(added anyway: rejection is off)"));
        }
        boolean ok = add ? core.bazaar().tracked.add(item) : core.bazaar().tracked.remove(item);
        if (!ok) {
            return fail(ctx, add ? "Not added: invalid item id, already tracked, or the list is full (12)."
                    : "That item is not tracked.");
        }
        return say(ctx, "Tracked items: " + SettingParser.display(core.bazaar().tracked));
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> slayerCommand() {
        return ClientCommands.literal("slayer")
                .executes(ctx -> {
                    SlayerTracker t = core.slayer().tracker();
                    say(ctx, "Slayer: " + t.state().name().toLowerCase(Locale.ROOT).replace('_', ' '));
                    plain(ctx, " §8•§r bosses killed: " + t.bossesKilled() + ", failed quests: " + t.failures());
                    plain(ctx, " §8•§r average quest: " + Text.duration(t.averageQuestMillis())
                            + String.format(Locale.ROOT, " (%.1f bosses/h)", t.bossesPerHour()));
                    return 1;
                })
                .then(ClientCommands.literal("reset").executes(ctx -> {
                    core.slayer().tracker().reset();
                    return say(ctx, "Slayer statistics reset.");
                }));
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> waypointCommand() {
        WaypointStore store = core.waypoints().store();
        return ClientCommands.literal("waypoint")
                .then(ClientCommands.literal("set")
                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                .executes(ctx -> {
                                    Optional<PlatformApi.PlayerPos> p = core.platform().playerPosition();
                                    if (p.isEmpty()) {
                                        return fail(ctx, "You are not in a world.");
                                    }
                                    PlatformApi.PlayerPos pos = p.get();
                                    return setWaypoint(ctx, (int) Math.floor(pos.x()), (int) Math.floor(pos.y()),
                                            (int) Math.floor(pos.z()));
                                })
                                .then(ClientCommands.argument("x", IntegerArgumentType.integer())
                                        .then(ClientCommands.argument("y", IntegerArgumentType.integer())
                                                .then(ClientCommands.argument("z", IntegerArgumentType.integer())
                                                        .executes(ctx -> setWaypoint(ctx,
                                                                IntegerArgumentType.getInteger(ctx, "x"),
                                                                IntegerArgumentType.getInteger(ctx, "y"),
                                                                IntegerArgumentType.getInteger(ctx, "z"))))))))
                .then(ClientCommands.literal("remove")
                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                .suggests((ctx, b) -> suggest(b, store.all().stream().map(WaypointStore.Waypoint::name).toList()))
                                .executes(ctx -> store.remove(StringArgumentType.getString(ctx, "name"))
                                        ? say(ctx, "Waypoint removed.") : fail(ctx, "No such waypoint."))))
                .then(ClientCommands.literal("list").executes(ctx -> {
                    if (store.all().isEmpty()) {
                        return say(ctx, "No waypoints yet. Use /skytop waypoint set <name>.");
                    }
                    say(ctx, "Waypoints:");
                    for (WaypointStore.Waypoint w : store.all()) {
                        plain(ctx, " §8•§r " + w.name() + " §7(" + w.x() + ", " + w.y() + ", " + w.z() + ")");
                    }
                    return 1;
                }))
                .then(ClientCommands.literal("clear").executes(ctx -> {
                    store.clear();
                    return say(ctx, "All waypoints removed.");
                }));
    }

    private int setWaypoint(CommandContext<FabricClientCommandSource> ctx, int x, int y, int z) {
        String error = core.waypoints().store().set(StringArgumentType.getString(ctx, "name"), x, y, z, 0xFFFFAA00);
        return error == null ? say(ctx, "Waypoint saved at " + x + ", " + y + ", " + z + ".") : fail(ctx, error);
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> shortcutCommand() {
        return ClientCommands.literal("shortcut")
                .executes(ctx -> {
                    openNextTick(() -> new ShortcutScreen(core, null));
                    return 1;
                })
                .then(ClientCommands.literal("list").executes(ctx -> {
                    if (core.shortcuts().all().isEmpty()) {
                        return say(ctx, "No shortcuts yet. Use /skytop shortcut add <name> <key> <command>.");
                    }
                    say(ctx, "Shortcuts:");
                    for (ShortcutManager.Shortcut s : core.shortcuts().all()) {
                        plain(ctx, " §8•§r " + s.label() + " §7[" + ShortcutManager.keyLabel(s.keyCode())
                                + "]§r /" + s.command());
                    }
                    return 1;
                }))
                .then(ClientCommands.literal("add")
                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                .then(ClientCommands.argument("key", StringArgumentType.word())
                                        .then(ClientCommands.argument("command", StringArgumentType.greedyString())
                                                .executes(this::addShortcut)))))
                .then(ClientCommands.literal("remove")
                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                .suggests((ctx, b) -> suggest(b, core.shortcuts().all().stream()
                                        .map(ShortcutManager.Shortcut::label).toList()))
                                .executes(ctx -> core.shortcuts().remove(StringArgumentType.getString(ctx, "name"))
                                        ? say(ctx, "Shortcut removed.") : fail(ctx, "No such shortcut."))));
    }

    private int addShortcut(CommandContext<FabricClientCommandSource> ctx) {
        String keyName = StringArgumentType.getString(ctx, "key").toLowerCase(Locale.ROOT);
        int code;
        try {
            code = InputConstants.getKey("key.keyboard." + keyName).getValue();
        } catch (IllegalArgumentException e) {
            return fail(ctx, "Unknown key '" + keyName + "'. Use names like h, f6, keypad.1, or set it in /skytop gui.");
        }
        String error = core.shortcuts().add(StringArgumentType.getString(ctx, "name"), StringArgumentType.getString(ctx, "command"), code);
        return error == null ? say(ctx, "Shortcut added.") : fail(ctx, error);
    }

    private int pv(CommandContext<FabricClientCommandSource> ctx, String player) {
        PlatformApi.ChatLine line = core.profileViewer().linkFor(player);
        if (line == null) {
            return fail(ctx, "That is not a valid Minecraft name (1-16 letters, digits or '_').");
        }
        core.platform().sendClientMessage(line);
        return 1;
    }

    // ---- configuration ----

    private LiteralArgumentBuilder<FabricClientCommandSource> configCommand() {
        return ClientCommands.literal("config")
                .then(ClientCommands.literal("reload").executes(ctx -> {
                    String note = core.reload();
                    return say(ctx, note.isEmpty() ? "Configuration reloaded from disk." : note);
                }))
                .then(ClientCommands.literal("backups").executes(ctx -> {
                    List<Path> backups = core.config().listBackups();
                    if (backups.isEmpty()) {
                        return say(ctx, "No backups yet. They are created automatically each time the file is saved.");
                    }
                    say(ctx, "Backups (newest first):");
                    for (Path p : backups) {
                        plain(ctx, " §8•§r " + p.getFileName());
                    }
                    return 1;
                }))
                .then(ClientCommands.literal("restore")
                        .then(ClientCommands.argument("file", StringArgumentType.greedyString())
                                .suggests((ctx, b) -> suggest(b, core.config().listBackups().stream()
                                        .map(p -> p.getFileName().toString()).toList()))
                                .executes(ctx -> core.restoreBackup(StringArgumentType.getString(ctx, "file"))
                                        ? say(ctx, "Configuration restored from backup.")
                                        : fail(ctx, "That backup does not exist or is not readable."))))
                .then(ClientCommands.literal("reset")
                        .executes(ctx -> say(ctx, "§eThis resets ALL Skytop settings, layouts and shortcuts to defaults. "
                                + "A backup is kept. Run §f/skytop config reset confirm§e to continue."))
                        .then(ClientCommands.literal("confirm").executes(ctx -> {
                            try {
                                Optional<Path> backup = core.resetAll();
                                return say(ctx, "Everything was reset to defaults."
                                        + backup.map(p -> " Previous settings saved as " + p.getFileName() + ".").orElse(""));
                            } catch (IOException e) {
                                return fail(ctx, "Could not reset: " + e.getClass().getSimpleName());
                            }
                        })));
    }

    // ---- updates and integrity ----

    private int updateCheck(CommandContext<FabricClientCommandSource> ctx) {
        say(ctx, "Asking GitHub for the latest release (api.github.com)...");
        core.scheduler().execute(() -> {
            String result = core.updates().check(true);
            core.platform().sendClientMessage(PlatformApi.ChatLine.plain(PREFIX + result));
        });
        return 1;
    }

    private int verifyJar(CommandContext<FabricClientCommandSource> ctx) {
        Optional<ModContainer> container = FabricLoader.getInstance().getModContainer("skytop");
        Path jar = null;
        if (container.isPresent()) {
            for (Path p : container.get().getOrigin().getPaths()) {
                if (p.toString().endsWith(".jar") && java.nio.file.Files.isRegularFile(p)) {
                    jar = p;
                    break;
                }
            }
        }
        if (jar == null) {
            return fail(ctx, "Skytop is not running from a .jar file (development environment?), so there is nothing to hash.");
        }
        final Path file = jar;
        say(ctx, "Computing SHA-256 of " + file.getFileName() + "...");
        core.scheduler().execute(() -> {
            String message;
            try {
                message = "SHA-256 of " + file.getFileName() + ":";
                core.platform().sendClientMessage(PlatformApi.ChatLine.plain(PREFIX + message));
                String digest = Integrity.sha256Hex(file);
                core.platform().sendClientMessage(new PlatformApi.ChatLine("\u00a7e" + digest,
                        PlatformApi.ClickKind.COPY_TEXT, digest, "Click to copy"));
                core.platform().sendClientMessage(PlatformApi.ChatLine.plain(PREFIX
                        + "Compare it with SHA256SUMS.txt on the official release page. If it differs, do not use this file."));
            } catch (IOException e) {
                core.platform().sendClientMessage(PlatformApi.ChatLine.plain(PREFIX + "Could not read the jar."));
            }
        });
        return 1;
    }

    // ---- diagnostics ----

    private int doctor(CommandContext<FabricClientCommandSource> ctx) {
        say(ctx, "Diagnostics for Skytop " + SkytopCore.VERSION);
        PlatformApi p = core.platform();
        plain(ctx, " §8•§r server: " + p.serverHost().orElse("(none)")
                + (p.onHypixel() ? " §a(Hypixel)" : ""));
        plain(ctx, " §8•§r Hypixel-only mode: " + (core.core().hypixelOnly.on() ? "on" : "off"));
        int on = 0;
        for (Module m : core.modules().all()) {
            if (m.isEnabled()) {
                on++;
            }
        }
        plain(ctx, " §8•§r modules enabled: " + on + "/" + core.modules().all().size());
        plain(ctx, " §8•§r config file: " + core.config().file().getFileName() + ", backups: "
                + core.config().listBackups().size());
        if (!core.lastLoadNote().isEmpty()) {
            plain(ctx, " §8•§r §elast load: " + core.lastLoadNote());
        }
        plain(ctx, " §8•§r /pv registered by Skytop: " + (core.profileViewer().takeOverPv.on() ? "yes" : "no")
                + (p.commandExists("pv") ? " §7(the current server also has /pv)" : ""));
        plain(ctx, " §8•§r network hosts Skytop may contact: " + String.join(", ",
                SecureHttp.DEFAULT_ALLOWED_HOSTS.stream().sorted().toList()));
        plain(ctx, " §8•§r Bazaar: " + core.bazaar().data().size() + " products loaded"
                + (core.bazaar().lastError().isEmpty() ? "" : ", last error: " + core.bazaar().lastError()));
        return 1;
    }

    private int security(CommandContext<FabricClientCommandSource> ctx) {
        say(ctx, "What Skytop does and does not touch:");
        String[] lines = {
                "It never asks for your Microsoft password.",
                "It does not read, store or send your Minecraft session or account tokens. The code that talks to the game "
                        + "only reads your position, in-game name and server address, and the build checks for this.",
                "Settings are saved locally in config/skytop/skytop.json (no credentials), with automatic backups.",
                "The only network access is HTTPS to the hosts listed in /skytop doctor; certificate checks stay on.",
                "No hidden telemetry. Nothing is sent about you.",
                "Shortcuts send exactly the command you typed, once per key press. There are no macros or automation.",
                "No software can promise to be unhackable. Keep your system updated and only install mods from sources you trust."};
        for (String l : lines) {
            plain(ctx, " §8•§r " + l);
        }
        return 1;
    }
}
