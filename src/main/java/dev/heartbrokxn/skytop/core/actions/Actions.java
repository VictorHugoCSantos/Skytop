package dev.heartbrokxn.skytop.core.actions;

import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.hud.HudElementSpec;
import dev.heartbrokxn.skytop.core.log.Log;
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

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Every operation the player can do on Skytop, in one place. The chat commands and the menu screens both call
 * these methods, so there is a single implementation of each feature and both always act on the same state.
 *
 * <p>Methods are synchronous and return an {@link ActionResult}, except the few that touch the network or
 * the disk for a while: those take a callback, run on Skytop's worker thread, refuse to start twice at the
 * same time, and report through {@link #isBusy(String)} so a screen can show a loading state.
 * Confirmation of destructive operations is the caller's job (a dialog in the menus, a {@code confirm}
 * word in chat); these methods do what they are told.
 */
public final class Actions {

    public enum ModuleOp { ON, OFF, TOGGLE }

    /** Busy keys of the asynchronous operations. */
    public static final String BUSY_BAZAAR = "bazaar";
    public static final String BUSY_DATA = "data";
    public static final String BUSY_UPDATE = "update";
    public static final String BUSY_VERIFY = "verify";

    private static final int WAYPOINT_COLOR = 0xFFFFAA00;

    private final SkytopCore core;
    private final Set<String> busy = ConcurrentHashMap.newKeySet();

    public Actions(SkytopCore core) {
        this.core = core;
    }

    // ---- asynchronous plumbing ----

    /** True while the asynchronous operation with this key is running. Safe to call from any thread. */
    public boolean isBusy(String key) {
        return busy.contains(key);
    }

    private void async(String key, Supplier<ActionResult> work, Consumer<ActionResult> done) {
        if (!busy.add(key)) {
            done.accept(ActionResult.fail("That is already running."));
            return;
        }
        try {
            core.scheduler().execute(() -> {
                ActionResult result;
                try {
                    result = work.get();
                } catch (RuntimeException e) {
                    Log.warn("Background operation '" + key + "' failed", e);
                    result = ActionResult.fail("Failed: " + e.getClass().getSimpleName());
                } finally {
                    busy.remove(key);
                }
                done.accept(result);
            });
        } catch (RuntimeException e) {
            busy.remove(key);
            done.accept(ActionResult.fail("Skytop is shutting down."));
        }
    }

    // ---- modules and settings ----

    public ActionResult module(String id, ModuleOp op) {
        Optional<Module> found = core.modules().find(id);
        if (found.isEmpty()) {
            return ActionResult.fail("Unknown module '" + id + "'.");
        }
        Module m = found.get();
        if (m.isAlwaysOn() && op != ModuleOp.ON) {
            return ActionResult.fail(m.name() + " cannot be switched off.");
        }
        if (!m.isAlwaysOn()) {
            boolean target = op == ModuleOp.TOGGLE ? !m.isEnabled() : op == ModuleOp.ON;
            core.modules().setEnabled(m.id(), target);
            core.requestSave();
        }
        return ActionResult.ok(m.name() + " is " + (m.isEnabled() ? "on" : "off") + ".");
    }

    public ActionResult moduleStatus(String id) {
        return core.modules().find(id)
                .map(m -> ActionResult.ok(m.name() + " is " + stateWord(m) + "."))
                .orElseGet(() -> ActionResult.fail("Unknown module '" + id + "'."));
    }

    public ActionResult moduleList() {
        List<String> lines = new ArrayList<>();
        for (Module m : core.modules().all()) {
            lines.add(m.id() + " (" + m.name() + "): " + stateWord(m));
        }
        return ActionResult.ok("Modules:", lines);
    }

    private static String stateWord(Module m) {
        return m.isAlwaysOn() ? "always on" : (m.isEnabled() ? "on" : "off");
    }

    public Optional<Setting<?>> findSetting(String moduleId, String key) {
        return core.modules().find(moduleId).flatMap(m -> {
            for (Setting<?> s : m.settings()) {
                if (s.key().equalsIgnoreCase(key)) {
                    return Optional.<Setting<?>>of(s);
                }
            }
            return Optional.<Setting<?>>empty();
        });
    }

    /** Lists the settings of a module (all of them, or only the one named by {@code key}). */
    public ActionResult describeSettings(String moduleId, String key) {
        Optional<Module> found = core.modules().find(moduleId);
        if (found.isEmpty()) {
            return ActionResult.fail("Unknown module '" + moduleId + "'.");
        }
        List<String> lines = new ArrayList<>();
        for (Setting<?> s : found.get().settings()) {
            if (key != null && !s.key().equalsIgnoreCase(key)) {
                continue;
            }
            lines.add(s.key() + " = " + SettingParser.display(s) + " [" + SettingParser.hint(s) + "] " + s.description());
        }
        if (lines.isEmpty()) {
            return ActionResult.fail(key == null ? found.get().name() + " has no settings."
                    : "No setting '" + key + "' in " + found.get().id() + ".");
        }
        return ActionResult.ok(found.get().name() + " settings:", lines);
    }

    public ActionResult setSetting(String moduleId, String key, String value) {
        Optional<Setting<?>> s = findSetting(moduleId, key);
        if (s.isEmpty()) {
            return ActionResult.fail("Unknown setting '" + key + "' in '" + moduleId + "'.");
        }
        String error = SettingParser.apply(s.get(), value);
        if (error != null) {
            return ActionResult.fail(error);
        }
        core.requestSave();
        return ActionResult.ok(s.get().label() + " = " + SettingParser.display(s.get()));
    }

    public ActionResult editList(String moduleId, String key, boolean add, String value) {
        Optional<Setting<?>> s = findSetting(moduleId, key);
        if (s.isEmpty() || !(s.get() instanceof StringListSetting list)) {
            return ActionResult.fail("That setting is not a list.");
        }
        boolean done = add ? list.add(value) : list.remove(value);
        if (!done) {
            return ActionResult.fail(add ? "Not added: invalid, already present, or the list is full."
                    : "That entry is not in the list.");
        }
        core.requestSave();
        return ActionResult.ok(list.label() + ": " + SettingParser.display(list));
    }

    public ActionResult resetModuleSettings(String moduleId) {
        Optional<Module> found = core.modules().find(moduleId);
        if (found.isEmpty()) {
            return ActionResult.fail("Unknown module '" + moduleId + "'.");
        }
        for (Setting<?> s : found.get().settings()) {
            s.reset();
        }
        core.requestSave();
        return ActionResult.ok(found.get().name() + " settings reset to defaults.");
    }

    // ---- HUD ----

    public ActionResult hudLayouts() {
        return ActionResult.ok("Layouts: " + String.join(", ", core.layouts().describe()), core.layouts().describe());
    }

    public ActionResult hudSwitch(String name) {
        return ActionResult.fromError(core.layouts().switchTo(name), "Layout switched.");
    }

    public ActionResult hudCreate(String name) {
        return ActionResult.fromError(core.layouts().create(name == null ? "" : name.strip()),
                "Layout created from the current one.");
    }

    public ActionResult hudRename(String oldName, String newName) {
        return ActionResult.fromError(core.layouts().rename(oldName, newName), "Layout renamed.");
    }

    public ActionResult hudDelete(String name) {
        return ActionResult.fromError(core.layouts().delete(name), "Layout deleted.");
    }

    public ActionResult hudResetLayout() {
        core.layouts().resetActiveLayout();
        return ActionResult.ok("Active layout reset to defaults.");
    }

    public ActionResult hudResetElement(String id) {
        if (core.layouts().spec(id).isEmpty()) {
            return ActionResult.fail("Unknown HUD element '" + id + "'.");
        }
        core.layouts().resetElement(id);
        return ActionResult.ok("Element reset.");
    }

    public ActionResult hudToggleElement(String id) {
        if (core.layouts().spec(id).isEmpty()) {
            return ActionResult.fail("Unknown HUD element '" + id + "'.");
        }
        var state = core.layouts().state(id);
        state.setEnabled(!state.isEnabled());
        core.layouts().changed();
        return ActionResult.ok(id + " is now " + (state.isEnabled() ? "visible" : "hidden") + ".");
    }

    public List<String> hudElementIds() {
        List<String> ids = new ArrayList<>();
        for (HudElementSpec spec : core.layouts().specs()) {
            ids.add(spec.id());
        }
        return ids;
    }

    // ---- Bazaar ----

    public ActionResult bazaarLines() {
        var tracked = core.bazaar().tracked.get();
        if (tracked.isEmpty()) {
            return ActionResult.ok("No tracked items yet. Add one, for example ENCHANTED_DIAMOND.");
        }
        List<String> lines = new ArrayList<>();
        for (String id : tracked) {
            lines.add(Text.stripFormatting(core.bazaar().describe(id)));
        }
        return ActionResult.ok("Bazaar (instant buy / instant sell):", lines);
    }

    public ActionResult bazaarPrice(String item) {
        String id = item == null ? "" : item.strip();
        if (id.isEmpty()) {
            return ActionResult.fail("Type an item id first.");
        }
        return ActionResult.ok(Text.stripFormatting(core.bazaar().describe(id)));
    }

    public ActionResult bazaarTrack(String item) {
        String id = item == null ? "" : item.strip();
        var validation = core.itemValidation();
        Optional<String> problem = validation.problem(id, core.bazaar().data());
        if (problem.isPresent() && validation.rejectUnknown.on()) {
            return ActionResult.fail(problem.get());
        }
        if (!core.bazaar().tracked.add(id)) {
            return ActionResult.fail("Not added: invalid item id, already tracked, or the list is full ("
                    + core.bazaar().tracked.maxItems() + ").");
        }
        core.requestSave();
        String note = problem.map(p -> " (" + p + " Added anyway: rejection is off.)").orElse("");
        return ActionResult.ok("Tracked items: " + SettingParser.display(core.bazaar().tracked) + note);
    }

    public ActionResult bazaarUntrack(String item) {
        if (!core.bazaar().tracked.remove(item == null ? "" : item.strip())) {
            return ActionResult.fail("That item is not tracked.");
        }
        core.requestSave();
        return ActionResult.ok("Tracked items: " + SettingParser.display(core.bazaar().tracked));
    }

    /** Downloads the public Bazaar prices on the worker thread. */
    public void bazaarRefresh(Consumer<ActionResult> done) {
        async(BUSY_BAZAAR, () -> {
            try {
                core.bazaar().refreshNow();
            } catch (SecureHttp.BlockedException e) {
                return ActionResult.fail("Blocked by Skytop's network allowlist.");
            } catch (IOException e) {
                return ActionResult.fail("Could not reach the Bazaar API.");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return ActionResult.fail("Interrupted.");
            }
            return core.bazaar().lastError().isEmpty()
                    ? ActionResult.ok("Bazaar updated (" + core.bazaar().data().size() + " products).")
                    : ActionResult.fail("Bazaar update failed: " + core.bazaar().lastError());
        }, done);
    }

    /** Records a trade you made by hand. Quantity and unit price accept short numbers such as 1.5k or 2m. */
    public ActionResult flipTrade(boolean buy, String item, String quantityText, String priceText) {
        double qty = Text.parseCompact(quantityText == null ? "" : quantityText.strip());
        double price = Text.parseCompact(priceText == null ? "" : priceText.strip());
        if (Double.isNaN(qty) || qty != Math.floor(qty) || Double.isNaN(price)) {
            return ActionResult.fail("Use plain or short numbers, e.g. 160 or 1.5k for the quantity and "
                    + "1250 or 1.2m for the unit price.");
        }
        String id = item == null ? "" : item.strip();
        var flips = core.bazaar().flips();
        var result = buy ? flips.buy(id, (long) qty, price)
                : flips.sell(id, (long) qty, price, core.bazaar().taxPercent());
        if (!result.ok()) {
            return ActionResult.fail(result.message());
        }
        core.requestSave();
        if (buy) {
            return ActionResult.ok(result.message() + " at " + Text.compactNumber(price) + " each.");
        }
        double p = result.profit();
        return ActionResult.ok(result.message() + ": " + (p >= 0 ? "+" : "") + Text.compactNumber(p) + " after tax.");
    }

    public ActionResult flipLines() {
        var f = core.bazaar().flips();
        List<String> lines = new ArrayList<>();
        lines.add("session profit: " + Text.compactNumber(f.sessionProfit()) + " in " + f.sessionSales() + " sales");
        lines.add("all-time profit: " + Text.compactNumber(f.allTimeProfit()));
        lines.add("held: " + f.heldItems() + " items worth " + Text.compactNumber(f.investedCost()) + " at cost");
        return ActionResult.ok("Flip tracker (you record trades by hand; nothing is detected automatically):", lines);
    }

    /** Trades of this session (newest first) and what is still held. */
    public ActionResult flipHistory() {
        var f = core.bazaar().flips();
        List<String> lines = new ArrayList<>();
        for (var t : f.recentTrades()) {
            lines.add((t.sale() ? "sold " : "bought ") + t.quantity() + " " + t.item() + " at "
                    + Text.compactNumber(t.unitPrice())
                    + (t.sale() ? " (" + (t.profit() >= 0 ? "+" : "") + Text.compactNumber(t.profit()) + ")" : ""));
        }
        for (var h : f.heldList()) {
            lines.add("holding " + h.quantity() + " " + h.item() + ", average cost " + Text.compactNumber(h.averageCost()));
        }
        return lines.isEmpty() ? ActionResult.ok("No trades recorded yet.")
                : ActionResult.ok("Session trades (newest first) and holdings:", lines);
    }

    public ActionResult flipResetSession() {
        core.bazaar().flips().resetSession();
        core.requestSave();
        return ActionResult.ok("Flip session reset.");
    }

    public ActionResult flipResetAll() {
        core.bazaar().flips().resetAll();
        core.requestSave();
        return ActionResult.ok("Flip tracker cleared.");
    }

    // ---- Slayer ----

    public ActionResult slayerLines() {
        SlayerTracker t = core.slayer().tracker();
        List<String> lines = new ArrayList<>();
        lines.add("bosses killed: " + t.bossesKilled() + ", failed quests: " + t.failures());
        lines.add("average quest: " + Text.duration(t.averageQuestMillis())
                + String.format(Locale.ROOT, " (%.1f bosses/h)", t.bossesPerHour()));
        if (t.state() != SlayerTracker.State.IDLE) {
            lines.add("current quest running for " + Text.duration(t.currentQuestMillis(core.platformNow())));
        }
        if (!t.bossType().isEmpty()) {
            lines.add("current boss: " + t.bossType()
                    + (t.xpNeeded() > 0 ? ", combat XP still needed: " + Text.compactNumber(t.xpNeeded()) : ""));
        }
        return ActionResult.ok("Slayer: " + t.state().name().toLowerCase(Locale.ROOT).replace('_', ' '), lines);
    }

    public ActionResult slayerReset() {
        core.slayer().tracker().reset();
        core.requestSave();
        return ActionResult.ok("Slayer statistics reset.");
    }

    // ---- waypoints ----

    private WaypointStore waypoints() {
        return core.waypoints().store();
    }

    public ActionResult waypointSet(String name, int x, int y, int z) {
        return ActionResult.fromError(waypoints().set(name == null ? "" : name.strip(), x, y, z, WAYPOINT_COLOR),
                "Waypoint saved at " + x + ", " + y + ", " + z + ".");
    }

    /** Saves a waypoint at the block the player is standing in. */
    public ActionResult waypointSetHere(String name) {
        Optional<PlatformApi.PlayerPos> pos = core.platform().playerPosition();
        if (pos.isEmpty()) {
            return ActionResult.fail("You are not in a world.");
        }
        PlatformApi.PlayerPos p = pos.get();
        return waypointSet(name, (int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z()));
    }

    public ActionResult waypointRemove(String name) {
        return waypoints().remove(name == null ? "" : name.strip())
                ? ActionResult.ok("Waypoint removed.") : ActionResult.fail("No such waypoint.");
    }

    public ActionResult waypointClear() {
        waypoints().clear();
        return ActionResult.ok("All waypoints removed.");
    }

    public ActionResult waypointLines() {
        List<String> lines = new ArrayList<>();
        for (WaypointStore.Waypoint w : waypoints().all()) {
            lines.add(w.name() + " (" + w.x() + ", " + w.y() + ", " + w.z() + ")");
        }
        return lines.isEmpty() ? ActionResult.ok("No waypoints yet.") : ActionResult.ok("Waypoints:", lines);
    }

    // ---- shortcuts ----

    public ActionResult shortcutAdd(String name, String command, int keyCode) {
        return ActionResult.fromError(core.shortcuts().add(name, command, keyCode), "Shortcut added.");
    }

    public ActionResult shortcutRemove(String name) {
        return core.shortcuts().remove(name == null ? "" : name.strip())
                ? ActionResult.ok("Shortcut removed.") : ActionResult.fail("No such shortcut.");
    }

    public ActionResult shortcutLines() {
        List<String> lines = new ArrayList<>();
        for (ShortcutManager.Shortcut s : core.shortcuts().all()) {
            lines.add(s.label() + " [" + ShortcutManager.keyLabel(s.keyCode()) + "] /" + s.command());
        }
        return lines.isEmpty() ? ActionResult.ok("No shortcuts yet.") : ActionResult.ok("Shortcuts:", lines);
    }

    // ---- player viewer ----

    /** The public profile page address for a name; the first detail line is the address. */
    public ActionResult profileUrl(String player) {
        String url = core.profileViewer().urlFor(player == null ? "" : player.strip());
        if (url == null) {
            return ActionResult.fail("That is not a valid Minecraft name (1-16 letters, digits or '_').");
        }
        return ActionResult.ok("Profile page on " + core.profileViewer().site.get() + ":", List.of(url));
    }

    /** Opens the profile page in the player's browser. */
    public ActionResult profileOpen(String player) {
        ActionResult url = profileUrl(player);
        if (!url.ok()) {
            return url;
        }
        return core.platform().openUrl(url.details().get(0))
                ? ActionResult.ok("Opening the profile in your browser.")
                : ActionResult.fail("Could not open the browser. Use 'Send link to chat' and click it there.");
    }

    /** Prints a clickable link in the local chat (nothing is sent to the server). */
    public ActionResult profileSendLink(String player) {
        PlatformApi.ChatLine line = core.profileViewer().linkFor(player == null ? "" : player.strip());
        if (line == null) {
            return ActionResult.fail("That is not a valid Minecraft name (1-16 letters, digits or '_').");
        }
        core.platform().sendClientMessage(line);
        return ActionResult.ok("Link sent to your chat (only you see it).");
    }

    /** Validates a player name for the in-game viewer. */
    public ActionResult pvCheckName(String player) {
        return dev.heartbrokxn.skytop.core.profile.ProfileService.isValidName(player == null ? "" : player.strip())
                ? ActionResult.ok("OK")
                : ActionResult.fail("That is not a valid Minecraft name (1-16 letters, digits or '_').");
    }

    /** Saves the player's own Hypixel API key (never shown again in full, never put in config.json). */
    public ActionResult pvKeySet(String key) {
        if (!dev.heartbrokxn.skytop.core.profile.ApiKeyStore.isValidFormat(key)) {
            return ActionResult.fail("That does not look like a Hypixel API key (letters, digits and '-', 16-64 characters).");
        }
        return core.profiles().keys().set(key)
                ? ActionResult.ok("API key saved (" + core.profiles().keys().masked() + "). It is only sent to api.hypixel.net.")
                : ActionResult.fail("The key could not be saved to disk.");
    }

    public ActionResult pvKeyClear() {
        core.profiles().keys().clear();
        core.profiles().reset();
        return ActionResult.ok("API key removed from this computer.");
    }

    public ActionResult pvKeyStatus() {
        var keys = core.profiles().keys();
        return keys.present()
                ? ActionResult.ok("Hypixel API key: set (" + keys.masked() + ").")
                : ActionResult.ok("Hypixel API key: not set. Get your own key at developer.hypixel.net and use /pv key <key>.");
    }

    // ---- configuration ----

    public ActionResult configReload() {
        String note = core.reload();
        return ActionResult.ok(note.isEmpty() ? "Configuration reloaded from disk." : note);
    }

    /** Back to defaults (a backup of the old file is kept). Callers must confirm with the player first. */
    public ActionResult configReset() {
        try {
            Optional<Path> backup = core.resetAll();
            return ActionResult.ok("Everything was reset to defaults."
                    + backup.map(p -> " Previous settings saved as " + p.getFileName() + ".").orElse(""));
        } catch (IOException e) {
            return ActionResult.fail("Could not reset: " + e.getClass().getSimpleName());
        }
    }

    public List<String> backupNames() {
        List<String> names = new ArrayList<>();
        for (Path p : core.config().listBackups()) {
            names.add(p.getFileName().toString());
        }
        return names;
    }

    public ActionResult configBackups() {
        List<String> names = backupNames();
        return names.isEmpty()
                ? ActionResult.ok("No backups yet. They are created automatically each time the file is saved.")
                : ActionResult.ok("Backups (newest first):", names);
    }

    public ActionResult configRestore(String fileName) {
        return core.restoreBackup(fileName == null ? "" : fileName.strip())
                ? ActionResult.ok("Configuration restored from backup.")
                : ActionResult.fail("That backup does not exist or is not readable.");
    }

    // ---- diagnostics, security, updates ----

    public List<String> doctorLines() {
        PlatformApi p = core.platform();
        List<String> lines = new ArrayList<>();
        lines.add("version: " + SkytopCore.VERSION);
        lines.add("server: " + p.serverHost().orElse("(none)") + (p.onHypixel() ? " (Hypixel)" : ""));
        lines.add("Hypixel-only mode: " + (core.core().hypixelOnly.on() ? "on" : "off"));
        int on = 0;
        for (Module m : core.modules().all()) {
            if (m.isEnabled()) {
                on++;
            }
        }
        lines.add("modules enabled: " + on + "/" + core.modules().all().size());
        lines.add("config file: " + core.config().file().getFileName() + ", backups: " + core.config().listBackups().size());
        if (!core.lastLoadNote().isEmpty()) {
            lines.add("last load: " + core.lastLoadNote());
        }
        lines.add("/pv registered by Skytop (needs restart to change): " + (core.profileViewer().takeOverPv.on() ? "yes" : "no")
                + (p.commandExists("pv") ? " (the current server also has /pv)" : ""));
        lines.add("network hosts Skytop may contact: " + String.join(", ",
                SecureHttp.DEFAULT_ALLOWED_HOSTS.stream().sorted().toList()));
        lines.add("Bazaar: " + core.bazaar().data().size() + " products loaded"
                + (core.bazaar().lastError().isEmpty() ? "" : ", last error: " + core.bazaar().lastError()));
        return lines;
    }

    public List<String> securityLines() {
        return List.of(
                "It never asks for your Microsoft password.",
                "It does not read, store or send your Minecraft session or account tokens. The code that talks to the "
                        + "game only reads your position, in-game name and server address, and the build checks for this.",
                "Settings are saved locally in config/skytop/skytop.json (no credentials), with automatic backups.",
                "The only network access is HTTPS to the hosts listed under Diagnostics; certificate checks stay on.",
                "No hidden telemetry. Nothing is sent about you.",
                "Shortcuts send exactly the command you typed, once per key press. There are no macros or automation.",
                "No software can promise to be unhackable. Keep your system updated and only install mods from "
                        + "sources you trust.");
    }

    /** Asks GitHub for the latest release (the only thing this does). */
    public void updateCheck(Consumer<ActionResult> done) {
        async(BUSY_UPDATE, () -> {
            String result = core.updates().check(true);
            return core.updates().lastCheckFailed() ? ActionResult.fail(result) : ActionResult.ok(result);
        }, done);
    }

    /** SHA-256 of the running jar, to compare with SHA256SUMS.txt on the release page. The digest is a detail line. */
    public void verifyJar(Consumer<ActionResult> done) {
        Optional<Path> jar = core.platform().modJarPath();
        if (jar.isEmpty()) {
            done.accept(ActionResult.fail("Skytop is not running from a .jar file (development environment?), "
                    + "so there is nothing to hash."));
            return;
        }
        Path file = jar.get();
        async(BUSY_VERIFY, () -> {
            try {
                String digest = Integrity.sha256Hex(file);
                return ActionResult.ok("SHA-256 of " + file.getFileName() + ":", List.of(digest));
            } catch (IOException e) {
                return ActionResult.fail("Could not read the jar.");
            }
        }, done);
    }

    // ---- live data, cache, Diana, order detection ----

    public ActionResult mayorLines() {
        return feed("Mayor", core.mayor().isEnabled(), core.mayor().lines());
    }

    public ActionResult fireSaleLines() {
        return feed("Fire Sales", core.fireSale().isEnabled(), core.fireSale().lines());
    }

    private static ActionResult feed(String title, boolean enabled, List<String> lines) {
        return enabled ? ActionResult.ok(title + ":", lines) : ActionResult.fail(title + " is off. Turn the module on first.");
    }

    public ActionResult dianaLines(boolean allTime) {
        var d = core.diana();
        if (!d.isEnabled()) {
            return ActionResult.fail("Diana is off. Turn the module on first.");
        }
        return ActionResult.ok("Diana " + (d.hunting() ? "hunting" : "not hunting") + " (ritual "
                + (d.ritualActive() ? "active" : "not active") + ", spade " + (d.spadeInHotbar() ? "in hotbar" : "not found") + ")",
                d.statsLines(allTime));
    }

    public ActionResult dianaResetSession() {
        core.diana().tracker().resetSession();
        return ActionResult.ok("Diana session statistics reset.");
    }

    public ActionResult dianaResetAll() {
        core.diana().tracker().resetAll();
        core.requestSave();
        return ActionResult.ok("All Diana statistics reset.");
    }

    public ActionResult cacheLines() {
        var list = core.cache().list();
        long now = core.platformNow();
        List<String> lines = new ArrayList<>();
        for (var info : list) {
            lines.add(info.name() + ": " + Text.compactNumber(info.bytes()) + " bytes, "
                    + Text.duration(Math.max(0, now - info.savedAt())) + " old");
        }
        return lines.isEmpty() ? ActionResult.ok("Nothing is stored yet.")
                : ActionResult.ok("Cached data (" + core.cache().directory() + "):", lines);
    }

    public ActionResult cacheClear() {
        return ActionResult.ok("Deleted " + core.cache().clear() + " cached file(s). They are downloaded again when needed.");
    }

    /** Refreshes the downloaded data of the modules that are on. Modules that are off download nothing. */
    public void dataRefresh(Consumer<ActionResult> done) {
        async(BUSY_DATA, () -> {
            if (core.itemBrowser().isEnabled() || core.itemValidation().isEnabled()) {
                core.items().refreshNow();
            }
            core.mayor().tick(true);
            core.fireSale().tick(true);
            return ActionResult.ok("Data refreshed for the modules that are on.");
        }, done);
    }

    public ActionResult ordersLines() {
        List<String> lines = new ArrayList<>();
        if (!core.bazaarOrders().isEnabled()) {
            lines.add("the module is off");
        }
        core.bazaarOrders().lastEvent().ifPresent(e -> lines.add("last: " + e.kind() + " " + e.itemName()));
        return ActionResult.ok("Bazaar order detection: " + core.bazaarOrders().statusLine(), lines);
    }

    public ActionResult ordersSamples() {
        List<String> samples = core.bazaarOrders().samples();
        int from = Math.max(0, samples.size() - 10);
        return ActionResult.ok(samples.size() + " recorded line(s) (stored only on this computer):",
                samples.subList(from, samples.size()));
    }

    public ActionResult ordersClearSamples() {
        core.bazaarOrders().clearSamples();
        return ActionResult.ok("Recorded Bazaar chat samples deleted.");
    }
}
