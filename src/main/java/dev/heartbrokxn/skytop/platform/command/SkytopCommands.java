package dev.heartbrokxn.skytop.platform.command;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.actions.ActionResult;
import dev.heartbrokxn.skytop.core.actions.Actions;
import dev.heartbrokxn.skytop.core.actions.Actions.ModuleOp;
import dev.heartbrokxn.skytop.core.platform.PlatformApi;
import dev.heartbrokxn.skytop.core.shortcut.ShortcutManager;
import dev.heartbrokxn.skytop.core.skyblock.WaypointStore;
import dev.heartbrokxn.skytop.platform.SkytopClient;
import dev.heartbrokxn.skytop.platform.screen.HomeScreen;
import dev.heartbrokxn.skytop.platform.screen.HudEditorScreen;
import dev.heartbrokxn.skytop.platform.screen.ProfileViewerScreen;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * Registers {@code /skytop}, its short form {@code /st} and {@code /pv} (the last can be switched off).
 * Typing {@code /skytop} or {@code /st} alone opens the Skytop menu, which gives access to everything.
 * The sub-commands are optional shortcuts for the chat: each one calls the same {@link Actions} method that the
 * matching menu button calls, so commands and menus can never disagree. Skytop registers exactly these client
 * commands and never changes, wraps or hides any other command.
 */
public final class SkytopCommands {

    private static final String PREFIX = "§6[Skytop]§r ";

    private final SkytopCore core;
    private final Actions actions;

    private SkytopCommands(SkytopCore core) {
        this.core = core;
        this.actions = core.actions();
    }

    public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher, SkytopCore core) {
        SkytopCommands c = new SkytopCommands(core);
        dispatcher.register(c.root("skytop"));
        dispatcher.register(c.root("st"));
        if (core.profileViewer().takeOverPv.on()) {
            dispatcher.register(c.pvCommand());
        }
    }

    /** {@code pv <player>} opens the viewer; {@code pv key ...}, {@code pv web <player>} and {@code pv status} are helpers. */
    private com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> pvCommand() {
        return ClientCommands.literal("pv")
                .executes(ctx -> openViewer(""))
                .then(ClientCommands.literal("key")
                        .then(ClientCommands.literal("clear").executes(ctx -> show(ctx, actions.pvKeyClear())))
                        .then(ClientCommands.argument("key", StringArgumentType.word())
                                .executes(ctx -> show(ctx, actions.pvKeySet(arg(ctx, "key")))))
                        .executes(ctx -> show(ctx, actions.pvKeyStatus())))
                .then(ClientCommands.literal("web")
                        .then(ClientCommands.argument("player", StringArgumentType.word())
                                .executes(ctx -> show(ctx, actions.profileSendLink(arg(ctx, "player"))))))
                .then(ClientCommands.argument("player", StringArgumentType.word())
                        .executes(ctx -> {
                            ActionResult check = actions.pvCheckName(arg(ctx, "player"));
                            return check.ok() ? openViewer(arg(ctx, "player")) : show(ctx, check);
                        }));
    }

    private int openViewer(String name) {
        SkytopClient.openScreenNextTick(() -> new ProfileViewerScreen(core, null, name));
        return 1;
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

    /** Prints a result: the message, then its detail lines as bullets; failures go out as errors. */
    private int show(CommandContext<FabricClientCommandSource> ctx, ActionResult r) {
        if (!r.ok()) {
            return fail(ctx, r.message());
        }
        say(ctx, r.message());
        for (String line : r.details()) {
            plain(ctx, " §8•§r " + line);
        }
        return 1;
    }

    /** Result of an operation that finished later, on the worker thread. */
    private void later(ActionResult r) {
        core.platform().sendClientMessage(PlatformApi.ChatLine.plain((r.ok() ? PREFIX : PREFIX + "§c") + r.message()));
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

    private List<String> settingKeys(String moduleId) {
        List<String> keys = new ArrayList<>();
        core.modules().find(moduleId).ifPresent(m -> m.settings().forEach(s -> keys.add(s.key())));
        return keys;
    }

    private static String arg(CommandContext<FabricClientCommandSource> ctx, String name) {
        return StringArgumentType.getString(ctx, name);
    }

    /** A literal that runs {@code body} and prints the result. */
    private LiteralArgumentBuilder<FabricClientCommandSource> simple(String name,
                                                                      java.util.function.Supplier<ActionResult> body) {
        return ClientCommands.literal(name).executes(ctx -> show(ctx, body.get()));
    }

    // ---- command tree ----

    private LiteralArgumentBuilder<FabricClientCommandSource> root(String name) {
        return ClientCommands.literal(name)
                .executes(ctx -> {
                    SkytopClient.openScreenNextTick(() -> new HomeScreen(core));
                    return 1;
                })
                .then(ClientCommands.literal("help").executes(this::help))
                .then(ClientCommands.literal("version").executes(ctx -> say(ctx,
                        "Skytop " + SkytopCore.VERSION + " by Heartbrokxn (beta: please report problems).")))
                .then(simple("modules", actions::moduleList))
                .then(moduleCommand())
                .then(getCommand())
                .then(setCommand())
                .then(listCommand())
                .then(hudCommand())
                .then(bazaarCommand())
                .then(slayerCommand())
                .then(waypointCommand())
                .then(shortcutCommand())
                .then(pvCommand())
                .then(configCommand())
                .then(ClientCommands.literal("update").executes(this::updateCheck))
                .then(ClientCommands.literal("verify").executes(this::verifyJar))
                .then(ClientCommands.literal("doctor").executes(this::doctor))
                .then(ClientCommands.literal("security").executes(ctx -> {
                    say(ctx, "What Skytop does and does not touch:");
                    actions.securityLines().forEach(l -> plain(ctx, " §8•§r " + l));
                    return 1;
                }))
                .then(simple("mayor", actions::mayorLines))
                .then(simple("firesale", actions::fireSaleLines))
                .then(dianaCommand())
                .then(ordersCommand())
                .then(cacheCommand());
    }

    private int help(CommandContext<FabricClientCommandSource> ctx) {
        say(ctx, "Skytop " + SkytopCore.VERSION + ": type §f/skytop§r or §f/st§r to open the menu. "
                + "Everything below is an optional shortcut for the chat:");
        String[] lines = {
                "/skytop modules | module <id> on|off|toggle",
                "/skytop get|set <module> [setting] [value]",
                "/skytop list <module> <setting> add|remove <value>",
                "/skytop hud edit|layouts|layout <name>|new <name>|delete <name>|reset [element]|toggle <element>",
                "/skytop bazaar [refresh|price <item>|add <item>|remove <item>]",
                "/skytop bazaar flip [history|buy|sell <item> <qty> <unit price>|reset session|reset all confirm]",
                "/skytop slayer [reset]",
                "/skytop waypoint set <name> [x y z] | remove <name> | list | clear",
                "/skytop shortcut list | add <name> <key> <command> | remove <name>",
                "/skytop pv <player> | key <hypixel key> | key clear | web <player>   (also /pv ...)",
                "/skytop config reload | reset [confirm] | backups | restore <file>",
                "/skytop doctor | security | update | verify",
                "/skytop mayor | firesale | diana [total|reset session|reset all] | orders [samples|clear] | cache [refresh|clear]"};
        for (String l : lines) {
            plain(ctx, " §8•§r " + l);
        }
        return 1;
    }

    // ---- modules and settings ----

    private LiteralArgumentBuilder<FabricClientCommandSource> moduleCommand() {
        return ClientCommands.literal("module")
                .then(ClientCommands.argument("id", StringArgumentType.word())
                        .suggests((ctx, b) -> suggest(b, core.modules().ids()))
                        .executes(ctx -> show(ctx, actions.moduleStatus(arg(ctx, "id"))))
                        .then(moduleOp("on", ModuleOp.ON))
                        .then(moduleOp("off", ModuleOp.OFF))
                        .then(moduleOp("toggle", ModuleOp.TOGGLE)));
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> moduleOp(String word, ModuleOp op) {
        return ClientCommands.literal(word).executes(ctx -> show(ctx, actions.module(arg(ctx, "id"), op)));
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> getCommand() {
        return ClientCommands.literal("get")
                .then(ClientCommands.argument("module", StringArgumentType.word())
                        .suggests((ctx, b) -> suggest(b, core.modules().ids()))
                        .executes(ctx -> show(ctx, actions.describeSettings(arg(ctx, "module"), null)))
                        .then(ClientCommands.argument("key", StringArgumentType.word())
                                .suggests((ctx, b) -> suggest(b, settingKeys(arg(ctx, "module"))))
                                .executes(ctx -> show(ctx, actions.describeSettings(arg(ctx, "module"), arg(ctx, "key"))))));
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> setCommand() {
        return ClientCommands.literal("set")
                .then(ClientCommands.argument("module", StringArgumentType.word())
                        .suggests((ctx, b) -> suggest(b, core.modules().ids()))
                        .then(ClientCommands.argument("key", StringArgumentType.word())
                                .suggests((ctx, b) -> suggest(b, settingKeys(arg(ctx, "module"))))
                                .then(ClientCommands.argument("value", StringArgumentType.greedyString())
                                        .executes(ctx -> show(ctx, actions.setSetting(arg(ctx, "module"),
                                                arg(ctx, "key"), arg(ctx, "value")))))));
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> listCommand() {
        return ClientCommands.literal("list")
                .then(ClientCommands.argument("module", StringArgumentType.word())
                        .suggests((ctx, b) -> suggest(b, core.modules().ids()))
                        .then(ClientCommands.argument("key", StringArgumentType.word())
                                .suggests((ctx, b) -> suggest(b, settingKeys(arg(ctx, "module"))))
                                .then(listEdit("add", true))
                                .then(listEdit("remove", false))));
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> listEdit(String word, boolean add) {
        return ClientCommands.literal(word)
                .then(ClientCommands.argument("value", StringArgumentType.greedyString())
                        .executes(ctx -> show(ctx, actions.editList(arg(ctx, "module"), arg(ctx, "key"), add, arg(ctx, "value")))));
    }

    // ---- HUD ----

    private LiteralArgumentBuilder<FabricClientCommandSource> hudCommand() {
        return ClientCommands.literal("hud")
                .then(ClientCommands.literal("edit").executes(ctx -> {
                    SkytopClient.openScreenNextTick(() -> new HudEditorScreen(core, null));
                    return 1;
                }))
                .then(simple("layouts", actions::hudLayouts))
                .then(layoutName("layout", false, actions::hudSwitch))
                .then(layoutName("new", true, actions::hudCreate))
                .then(layoutName("delete", false, actions::hudDelete))
                .then(ClientCommands.literal("reset")
                        .executes(ctx -> show(ctx, actions.hudResetLayout()))
                        .then(ClientCommands.argument("element", StringArgumentType.word())
                                .suggests((ctx, b) -> suggest(b, actions.hudElementIds()))
                                .executes(ctx -> show(ctx, actions.hudResetElement(arg(ctx, "element"))))))
                .then(ClientCommands.literal("toggle")
                        .then(ClientCommands.argument("element", StringArgumentType.word())
                                .suggests((ctx, b) -> suggest(b, actions.hudElementIds()))
                                .executes(ctx -> show(ctx, actions.hudToggleElement(arg(ctx, "element"))))));
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> layoutName(String word, boolean freeName,
                                                                         Function<String, ActionResult> op) {
        RequiredArgumentBuilder<FabricClientCommandSource, String> name = ClientCommands.argument("name",
                StringArgumentType.greedyString());
        if (!freeName) {
            name = name.suggests((ctx, b) -> suggest(b, core.layouts().layoutNames()));
        }
        return ClientCommands.literal(word).then(name.executes(ctx -> show(ctx, op.apply(arg(ctx, "name")))));
    }

    // ---- SkyBlock modules ----

    private LiteralArgumentBuilder<FabricClientCommandSource> bazaarCommand() {
        return ClientCommands.literal("bazaar")
                .executes(ctx -> show(ctx, actions.bazaarLines()))
                .then(ClientCommands.literal("refresh").executes(ctx -> {
                    say(ctx, "Downloading Bazaar prices...");
                    actions.bazaarRefresh(this::later);
                    return 1;
                }))
                .then(flipCommand())
                .then(ClientCommands.literal("price")
                        .then(ClientCommands.argument("item", StringArgumentType.greedyString())
                                .executes(ctx -> show(ctx, actions.bazaarPrice(arg(ctx, "item"))))))
                .then(ClientCommands.literal("add")
                        .then(ClientCommands.argument("item", StringArgumentType.greedyString())
                                .executes(ctx -> show(ctx, actions.bazaarTrack(arg(ctx, "item"))))))
                .then(ClientCommands.literal("remove")
                        .then(ClientCommands.argument("item", StringArgumentType.greedyString())
                                .suggests((ctx, b) -> suggest(b, core.bazaar().tracked.get()))
                                .executes(ctx -> show(ctx, actions.bazaarUntrack(arg(ctx, "item"))))));
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> flipCommand() {
        return ClientCommands.literal("flip")
                .executes(ctx -> show(ctx, actions.flipLines()))
                .then(simple("history", actions::flipHistory))
                .then(ClientCommands.literal("buy").then(flipArgs(true)))
                .then(ClientCommands.literal("sell").then(flipArgs(false)))
                .then(ClientCommands.literal("reset")
                        .then(ClientCommands.literal("session").executes(ctx -> show(ctx, actions.flipResetSession())))
                        .then(ClientCommands.literal("all")
                                .executes(ctx -> say(ctx, "§eThis forgets everything the flip tracker recorded, including "
                                        + "held items. Run §f/skytop bazaar flip reset all confirm§e to continue."))
                                .then(ClientCommands.literal("confirm")
                                        .executes(ctx -> show(ctx, actions.flipResetAll())))));
    }

    private RequiredArgumentBuilder<FabricClientCommandSource, String> flipArgs(boolean buy) {
        return ClientCommands.argument("item", StringArgumentType.word())
                .then(ClientCommands.argument("quantity", StringArgumentType.word())
                        .then(ClientCommands.argument("price", StringArgumentType.word())
                                .executes(ctx -> show(ctx, actions.flipTrade(buy, arg(ctx, "item"),
                                        arg(ctx, "quantity"), arg(ctx, "price"))))));
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> slayerCommand() {
        return ClientCommands.literal("slayer")
                .executes(ctx -> show(ctx, actions.slayerLines()))
                .then(ClientCommands.literal("reset").executes(ctx -> show(ctx, actions.slayerReset())));
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> waypointCommand() {
        WaypointStore store = core.waypoints().store();
        return ClientCommands.literal("waypoint")
                .then(ClientCommands.literal("set")
                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                .executes(ctx -> show(ctx, actions.waypointSetHere(arg(ctx, "name"))))
                                .then(ClientCommands.argument("x", IntegerArgumentType.integer())
                                        .then(ClientCommands.argument("y", IntegerArgumentType.integer())
                                                .then(ClientCommands.argument("z", IntegerArgumentType.integer())
                                                        .executes(ctx -> show(ctx, actions.waypointSet(arg(ctx, "name"),
                                                                IntegerArgumentType.getInteger(ctx, "x"),
                                                                IntegerArgumentType.getInteger(ctx, "y"),
                                                                IntegerArgumentType.getInteger(ctx, "z")))))))))
                .then(ClientCommands.literal("remove")
                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                .suggests((ctx, b) -> suggest(b, store.all().stream().map(WaypointStore.Waypoint::name).toList()))
                                .executes(ctx -> show(ctx, actions.waypointRemove(arg(ctx, "name"))))))
                .then(simple("list", actions::waypointLines))
                .then(simple("clear", actions::waypointClear));
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> shortcutCommand() {
        return ClientCommands.literal("shortcut")
                .executes(ctx -> show(ctx, actions.shortcutLines()))
                .then(simple("list", actions::shortcutLines))
                .then(ClientCommands.literal("add")
                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                .then(ClientCommands.argument("key", StringArgumentType.word())
                                        .then(ClientCommands.argument("command", StringArgumentType.greedyString())
                                                .executes(this::addShortcut)))))
                .then(ClientCommands.literal("remove")
                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                .suggests((ctx, b) -> suggest(b, core.shortcuts().all().stream()
                                        .map(ShortcutManager.Shortcut::label).toList()))
                                .executes(ctx -> show(ctx, actions.shortcutRemove(arg(ctx, "name"))))));
    }

    private int addShortcut(CommandContext<FabricClientCommandSource> ctx) {
        String keyName = arg(ctx, "key").toLowerCase(Locale.ROOT);
        int code;
        try {
            code = InputConstants.getKey("key.keyboard." + keyName).getValue();
        } catch (IllegalArgumentException e) {
            return fail(ctx, "Unknown key '" + keyName + "'. Use names like h, f6, keypad.1, or pick the key in the menu.");
        }
        return show(ctx, actions.shortcutAdd(arg(ctx, "name"), arg(ctx, "command"), code));
    }

    // ---- configuration ----

    private LiteralArgumentBuilder<FabricClientCommandSource> configCommand() {
        return ClientCommands.literal("config")
                .then(simple("reload", actions::configReload))
                .then(simple("backups", actions::configBackups))
                .then(ClientCommands.literal("restore")
                        .then(ClientCommands.argument("file", StringArgumentType.greedyString())
                                .suggests((ctx, b) -> suggest(b, actions.backupNames()))
                                .executes(ctx -> show(ctx, actions.configRestore(arg(ctx, "file"))))))
                .then(ClientCommands.literal("reset")
                        .executes(ctx -> say(ctx, "§eThis resets ALL Skytop settings, layouts and shortcuts to defaults. "
                                + "A backup is kept. Run §f/skytop config reset confirm§e to continue."))
                        .then(ClientCommands.literal("confirm").executes(ctx -> show(ctx, actions.configReset()))));
    }

    // ---- diagnostics, updates and integrity ----

    private int updateCheck(CommandContext<FabricClientCommandSource> ctx) {
        say(ctx, "Asking GitHub for the latest release (api.github.com)...");
        actions.updateCheck(this::later);
        return 1;
    }

    private int verifyJar(CommandContext<FabricClientCommandSource> ctx) {
        say(ctx, "Computing the SHA-256 of the Skytop jar...");
        actions.verifyJar(r -> {
            later(r);
            if (r.ok() && !r.details().isEmpty()) {
                String digest = r.details().get(0);
                core.platform().sendClientMessage(new PlatformApi.ChatLine("§e" + digest,
                        PlatformApi.ClickKind.COPY_TEXT, digest, "Click to copy"));
                core.platform().sendClientMessage(PlatformApi.ChatLine.plain(PREFIX
                        + "Compare it with SHA256SUMS.txt on the official release page. If it differs, do not use this file."));
            }
        });
        return 1;
    }

    private int doctor(CommandContext<FabricClientCommandSource> ctx) {
        say(ctx, "Diagnostics for Skytop " + SkytopCore.VERSION);
        actions.doctorLines().forEach(l -> plain(ctx, " §8•§r " + l));
        return 1;
    }

    // ---- data, Diana, order detection, cache ----

    private LiteralArgumentBuilder<FabricClientCommandSource> dianaCommand() {
        return ClientCommands.literal("diana")
                .executes(ctx -> show(ctx, actions.dianaLines(false)))
                .then(ClientCommands.literal("total").executes(ctx -> show(ctx, actions.dianaLines(true))))
                .then(ClientCommands.literal("reset")
                        .then(ClientCommands.literal("session").executes(ctx -> show(ctx, actions.dianaResetSession())))
                        .then(ClientCommands.literal("all").executes(ctx -> show(ctx, actions.dianaResetAll()))));
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> ordersCommand() {
        return ClientCommands.literal("orders")
                .executes(ctx -> show(ctx, actions.ordersLines()))
                .then(simple("samples", actions::ordersSamples))
                .then(simple("clear", actions::ordersClearSamples));
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> cacheCommand() {
        return ClientCommands.literal("cache")
                .executes(ctx -> show(ctx, actions.cacheLines()))
                .then(ClientCommands.literal("refresh").executes(ctx -> {
                    say(ctx, "Refreshing data for the modules that are on...");
                    actions.dataRefresh(this::later);
                    return 1;
                }))
                .then(simple("clear", actions::cacheClear));
    }
}
