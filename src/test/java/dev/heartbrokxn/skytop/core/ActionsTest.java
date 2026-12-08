package dev.heartbrokxn.skytop.core;

import static org.junit.Assert.*;

import dev.heartbrokxn.skytop.core.actions.ActionResult;
import dev.heartbrokxn.skytop.core.actions.Actions;
import dev.heartbrokxn.skytop.core.actions.Actions.ModuleOp;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** The operations shared by the chat commands and the menu screens. */
public class ActionsTest {

    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    private FakePlatform platform;
    private SkytopCore core;
    private Actions actions;

    @Before public void setUp() {
        platform = new FakePlatform();
        core = new SkytopCore(platform, tmp.getRoot().toPath());
        core.start();
        actions = core.actions();
    }

    @After public void tearDown() {
        core.shutdown();
    }

    private static void assertOk(ActionResult r) {
        assertTrue(r.message(), r.ok());
    }

    private static void assertFail(ActionResult r) {
        assertFalse(r.message(), r.ok());
    }

    // ---- modules and settings ----

    @Test public void moduleSwitchActsOnTheRealModule() {
        assertFalse(core.bazaar().isEnabled());
        assertOk(actions.module("bazaar", ModuleOp.ON));
        assertTrue(core.bazaar().isEnabled());
        assertOk(actions.module("bazaar", ModuleOp.TOGGLE));
        assertFalse(core.bazaar().isEnabled());
        assertOk(actions.module("bazaar", ModuleOp.OFF));
        assertFalse(core.bazaar().isEnabled());
        assertFail(actions.module("nope", ModuleOp.ON));
        assertTrue(actions.moduleStatus("bazaar").message().contains("off"));
        assertFail(actions.moduleStatus("nope"));
    }

    @Test public void alwaysOnModuleCannotBeSwitchedOff() {
        assertFail(actions.module("core", ModuleOp.OFF));
        assertFail(actions.module("core", ModuleOp.TOGGLE));
        assertTrue(core.core().isEnabled());
    }

    @Test public void moduleListNamesEveryModule() {
        ActionResult r = actions.moduleList();
        assertEquals(core.modules().all().size(), r.details().size());
        assertTrue(r.details().stream().anyMatch(l -> l.startsWith("bazaar (")));
    }

    @Test public void settingsGetAndSet() {
        ActionResult all = actions.describeSettings("bazaar", null);
        assertOk(all);
        assertTrue(all.details().stream().anyMatch(l -> l.startsWith("tracked = ")));
        assertOk(actions.describeSettings("bazaar", "showSpread"));
        assertFail(actions.describeSettings("bazaar", "nothing"));
        assertFail(actions.describeSettings("nope", null));

        assertOk(actions.setSetting("bazaar", "showSpread", "false"));
        assertFalse(core.bazaar().showSpread.on());
        assertOk(actions.setSetting("bazaar", "refreshSeconds", "120"));
        assertEquals(120, core.bazaar().refreshSeconds.value());
        assertFail(actions.setSetting("bazaar", "refreshSeconds", "abc"));
        assertFail(actions.setSetting("bazaar", "unknownKey", "1"));
        assertFail(actions.setSetting("nope", "x", "1"));
        assertEquals(120, core.bazaar().refreshSeconds.value());
    }

    @Test public void listSettingsAddAndRemove() {
        assertOk(actions.editList("bazaar", "tracked", true, "ENCHANTED_DIAMOND"));
        assertTrue(core.bazaar().tracked.get().contains("ENCHANTED_DIAMOND"));
        assertFail(actions.editList("bazaar", "tracked", true, "ENCHANTED_DIAMOND"));
        assertOk(actions.editList("bazaar", "tracked", false, "enchanted_diamond"));
        assertTrue(core.bazaar().tracked.get().isEmpty());
        assertFail(actions.editList("bazaar", "tracked", false, "ENCHANTED_DIAMOND"));
        assertFail(actions.editList("bazaar", "showSpread", true, "x"));
    }

    @Test public void resetModuleSettings() {
        core.bazaar().refreshSeconds.set(300);
        assertOk(actions.resetModuleSettings("bazaar"));
        assertTrue(core.bazaar().refreshSeconds.isDefault());
        assertFail(actions.resetModuleSettings("nope"));
    }

    // ---- HUD ----

    @Test public void hudLayoutLifecycle() {
        assertOk(actions.hudCreate("farming"));
        assertEquals("farming", core.layouts().activeName());
        assertFail(actions.hudCreate("farming"));
        assertFail(actions.hudCreate("bad/name"));
        assertOk(actions.hudSwitch("default"));
        assertEquals("default", core.layouts().activeName());
        assertOk(actions.hudRename("farming", "mining"));
        assertTrue(core.layouts().layoutNames().contains("mining"));
        assertFalse(core.layouts().layoutNames().contains("farming"));
        assertFail(actions.hudRename("farming", "x"));
        assertFail(actions.hudRename("mining", "default"));
        assertFail(actions.hudRename("mining", "bad/name"));
        assertOk(actions.hudDelete("mining"));
        assertFail(actions.hudDelete("mining"));
        assertFail(actions.hudDelete("default"));
        assertOk(actions.hudLayouts());
    }

    @Test public void renamingKeepsContentOrderAndActiveLayout() {
        core.layouts().create("b");
        core.layouts().create("c");
        String id = core.layouts().specs().get(0).id();
        core.layouts().state(id).setEnabled(false);
        assertEquals("c", core.layouts().activeName());
        assertOk(actions.hudRename("c", "Charlie"));
        assertEquals("Charlie", core.layouts().activeName());
        assertEquals(List.of("default", "b", "Charlie"), core.layouts().layoutNames());
        assertFalse("contents kept", core.layouts().state(id).isEnabled());
        assertOk(actions.hudRename("b", "B"));
        assertEquals(List.of("default", "B", "Charlie"), core.layouts().layoutNames());
        assertOk(actions.hudRename("B", "B"));
    }

    @Test public void hudElementToggleAndReset() {
        String id = actions.hudElementIds().get(0);
        boolean before = core.layouts().state(id).isEnabled();
        assertOk(actions.hudToggleElement(id));
        assertEquals(!before, core.layouts().state(id).isEnabled());
        assertOk(actions.hudResetElement(id));
        assertEquals(core.layouts().spec(id).get().defaults().isEnabled(), core.layouts().state(id).isEnabled());
        assertFail(actions.hudToggleElement("nope"));
        assertFail(actions.hudResetElement("nope"));
        assertOk(actions.hudResetLayout());
    }

    // ---- Bazaar ----

    @Test public void bazaarTrackedItems() {
        assertTrue(actions.bazaarLines().message().startsWith("No tracked items"));
        assertOk(actions.bazaarTrack("ENCHANTED_DIAMOND"));
        assertFail(actions.bazaarTrack("ENCHANTED_DIAMOND"));
        assertFail(actions.bazaarTrack("not an id!"));
        ActionResult lines = actions.bazaarLines();
        assertEquals(1, lines.details().size());
        assertFalse("no colour codes in plain results", lines.details().get(0).contains("§"));
        assertOk(actions.bazaarPrice("ENCHANTED_DIAMOND"));
        assertFail(actions.bazaarPrice("  "));
        assertOk(actions.bazaarUntrack("ENCHANTED_DIAMOND"));
        assertFail(actions.bazaarUntrack("ENCHANTED_DIAMOND"));
    }

    @Test public void flipTradesUseShortNumbersAndTax() {
        assertOk(actions.flipTrade(true, "ENCHANTED_DIAMOND", "1.5k", "1.2k"));
        assertEquals(1500, core.bazaar().flips().held("ENCHANTED_DIAMOND"));
        ActionResult sell = actions.flipTrade(false, "ENCHANTED_DIAMOND", "500", "2k");
        assertOk(sell);
        assertTrue(sell.message(), sell.message().contains("+"));
        assertEquals(1000, core.bazaar().flips().held("ENCHANTED_DIAMOND"));
        assertEquals(1, core.bazaar().flips().sessionSales());
        assertFail(actions.flipTrade(true, "X", "1.5", "10"));
        assertFail(actions.flipTrade(true, "X", "ten", "10"));
        assertFail(actions.flipTrade(true, "X", "10", "cheap"));
        assertFail(actions.flipTrade(false, "NEVER_BOUGHT", "1", "10"));
        assertEquals(1000, core.bazaar().flips().held("ENCHANTED_DIAMOND"));
        assertTrue(actions.flipLines().details().get(0).startsWith("session profit"));
    }

    @Test public void flipHistoryListsTradesAndHoldings() {
        assertEquals("No trades recorded yet.", actions.flipHistory().message());
        actions.flipTrade(true, "A", "10", "5");
        actions.flipTrade(false, "A", "4", "9");
        ActionResult h = actions.flipHistory();
        assertTrue(h.details().get(0).startsWith("sold 4 A at"));
        assertTrue(h.details().get(1).startsWith("bought 10 A at"));
        assertTrue(h.details().get(2).startsWith("holding 6 A"));
        for (int i = 0; i < 40; i++) {
            actions.flipTrade(true, "B", "1", "1");
        }
        assertEquals(dev.heartbrokxn.skytop.core.skyblock.FlipTracker.MAX_HISTORY,
                core.bazaar().flips().recentTrades().size());
        actions.flipResetSession();
        assertTrue(core.bazaar().flips().recentTrades().isEmpty());
        assertEquals("holdings survive a session reset", 2, core.bazaar().flips().heldList().size());
    }

    @Test public void flipResets() {
        actions.flipTrade(true, "A", "10", "5");
        actions.flipTrade(false, "A", "4", "9");
        assertOk(actions.flipResetSession());
        assertEquals(0, core.bazaar().flips().sessionSales());
        assertEquals("session reset keeps what is held", 6, core.bazaar().flips().held("A"));
        assertOk(actions.flipResetAll());
        assertEquals(0, core.bazaar().flips().held("A"));
        assertEquals(0.0, core.bazaar().flips().allTimeProfit(), 0.0);
    }

    // ---- Slayer ----

    @Test public void slayerReset() {
        core.slayer().tracker().onChat("SLAYER QUEST STARTED!", platform.now);
        core.slayer().tracker().onChat("SLAYER QUEST COMPLETE!", platform.now + 1000);
        assertOk(actions.slayerLines());
        assertOk(actions.slayerReset());
        assertEquals(0, core.slayer().tracker().bossesKilled());
        assertEquals(0, core.slayer().tracker().failures());
    }

    // ---- waypoints ----

    @Test public void waypointLifecycle() {
        assertEquals("No waypoints yet.", actions.waypointLines().message());
        assertOk(actions.waypointSet("base", 10, 70, -20));
        assertTrue(actions.waypointLines().details().get(0).contains("10, 70, -20"));
        platform.pos = java.util.Optional.of(new dev.heartbrokxn.skytop.core.platform.PlatformApi.PlayerPos(5.7, 64.2, -3.1, 0, 0));
        assertOk(actions.waypointSetHere("here"));
        var here = core.waypoints().store().find("here").orElseThrow();
        assertEquals(5, here.x());
        assertEquals(64, here.y());
        assertEquals("floor of a negative coordinate", -4, here.z());
        platform.pos = java.util.Optional.empty();
        assertFail(actions.waypointSetHere("nowhere"));
        assertFail(actions.waypointSet("bad name!", 0, 0, 0));
        assertOk(actions.waypointRemove("base"));
        assertFail(actions.waypointRemove("base"));
        assertOk(actions.waypointClear());
        assertTrue(core.waypoints().store().all().isEmpty());
    }

    // ---- shortcuts ----

    @Test public void shortcutLifecycle() {
        assertOk(actions.shortcutAdd("hub", "warp hub", 72));
        assertEquals(1, core.shortcuts().all().size());
        assertEquals("hub [" + dev.heartbrokxn.skytop.core.shortcut.ShortcutManager.keyLabel(72) + "] /warp hub",
                actions.shortcutLines().details().get(0));
        assertFail(actions.shortcutAdd("hub", "warp hub", 73));
        assertFail(actions.shortcutAdd("empty", "", 74));
        assertOk(actions.shortcutRemove("hub"));
        assertFail(actions.shortcutRemove("hub"));
    }

    // ---- player viewer ----

    @Test public void profileViewerOpensOnlyBuiltAddresses() {
        ActionResult url = actions.profileUrl("Heartbrokxn");
        assertOk(url);
        assertEquals("https://sky.shiiyu.moe/stats/Heartbrokxn", url.details().get(0));
        assertOk(actions.profileOpen("Heartbrokxn"));
        assertEquals(List.of("https://sky.shiiyu.moe/stats/Heartbrokxn"), platform.opened);
        assertFail(actions.profileUrl("bad name"));
        assertFail(actions.profileUrl("../evil"));
        assertFail(actions.profileUrl(""));
        assertFail(actions.profileUrl("12345678901234567"));
        assertFail(actions.profileOpen("bad name"));
        assertEquals(1, platform.opened.size());
        platform.canOpenUrl = false;
        assertFail(actions.profileOpen("Heartbrokxn"));
        core.profileViewer().site.set("Plancke");
        assertEquals("https://plancke.io/hypixel/player/stats/Abc", actions.profileUrl("Abc").details().get(0));
        assertOk(actions.profileSendLink("Abc"));
        assertEquals(dev.heartbrokxn.skytop.core.platform.PlatformApi.ClickKind.OPEN_URL,
                platform.chat.get(platform.chat.size() - 1).click());
        assertFail(actions.profileSendLink("no way"));
    }

    // ---- configuration ----

    @Test public void configResetBackupsAndRestore() {
        core.bazaar().refreshSeconds.set(200);
        core.saveNow();
        core.bazaar().refreshSeconds.set(400);
        core.saveNow();
        assertFalse(actions.backupNames().isEmpty());
        assertOk(actions.configBackups());
        assertOk(actions.configReload());
        assertEquals(400, core.bazaar().refreshSeconds.value());
        String newest = actions.backupNames().get(0);
        assertOk(actions.configRestore(newest));
        assertFail(actions.configRestore("not-a-backup.json"));
        assertFail(actions.configRestore("../../etc/passwd"));
        core.actions().module("bazaar", ModuleOp.ON);
        assertOk(actions.configReset());
        assertTrue(core.bazaar().refreshSeconds.isDefault());
        assertFalse("modules are off again after a reset", core.bazaar().isEnabled());
    }

    // ---- diagnostics ----

    @Test public void doctorAndSecurityTextIsPlainAndComplete() {
        List<String> doctor = actions.doctorLines();
        assertTrue(doctor.get(0).contains(SkytopCore.VERSION));
        assertTrue(doctor.stream().anyMatch(l -> l.startsWith("network hosts")));
        assertTrue(doctor.stream().noneMatch(l -> l.contains("§")));
        assertTrue(actions.securityLines().size() >= 5);
        assertTrue(actions.securityLines().stream().anyMatch(l -> l.contains("tokens")));
    }

    @Test public void verifyJarHashesInBackground() throws Exception {
        AtomicReference<ActionResult> got = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        actions.verifyJar(r -> { got.set(r); done.countDown(); });
        assertTrue(done.await(5, TimeUnit.SECONDS));
        assertFail(got.get());

        Path jar = tmp.newFile("skytop-test.jar").toPath();
        Files.write(jar, "abc".getBytes(StandardCharsets.UTF_8));
        platform.jar = java.util.Optional.of(jar);
        CountDownLatch done2 = new CountDownLatch(1);
        actions.verifyJar(r -> { got.set(r); done2.countDown(); });
        assertTrue(done2.await(5, TimeUnit.SECONDS));
        assertOk(got.get());
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", got.get().details().get(0));
        assertFalse(actions.isBusy(Actions.BUSY_VERIFY));
    }

    // ---- live data ----

    @Test public void dataLinesExplainWhenAModuleIsOff() {
        assertFail(actions.mayorLines());
        assertFail(actions.fireSaleLines());
        assertFail(actions.dianaLines(false));
        assertOk(actions.ordersLines());
        assertOk(actions.cacheLines());
        assertOk(actions.ordersSamples());
        assertOk(actions.ordersClearSamples());
        assertOk(actions.cacheClear());
    }

    @Test public void dianaResets() {
        actions.module("diana", ModuleOp.ON);
        assertOk(actions.dianaLines(true));
        assertOk(actions.dianaResetSession());
        assertOk(actions.dianaResetAll());
    }

    @Test public void actionResultDetailsAreImmutable() {
        ActionResult r = ActionResult.ok("x", new java.util.ArrayList<>(List.of("a")));
        try {
            r.details().add("b");
            fail();
        } catch (UnsupportedOperationException expected) { /* ok */ }
        assertEquals("done", ActionResult.fromError(null, "done").message());
        assertFalse(ActionResult.fromError("bad", "done").ok());
    }
}
