package dev.heartbrokxn.skytop.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import dev.heartbrokxn.skytop.core.event.Events;
import dev.heartbrokxn.skytop.core.hud.HudAnchor;
import dev.heartbrokxn.skytop.core.hud.HudElementState;
import dev.heartbrokxn.skytop.core.hud.HudGeometry;
import dev.heartbrokxn.skytop.core.hud.LayoutManager;
import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.module.Module;
import dev.heartbrokxn.skytop.core.module.ModuleManager;
import dev.heartbrokxn.skytop.core.shortcut.ShortcutManager;
import dev.heartbrokxn.skytop.core.skyblock.BazaarData;
import dev.heartbrokxn.skytop.core.skyblock.SlayerTracker;
import dev.heartbrokxn.skytop.core.skyblock.WaypointStore;

import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class CoreBehaviourTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private SkytopCore newCore(FakePlatform p) {
        SkytopCore core = new SkytopCore(p, tmp.getRoot().toPath());
        core.start();
        return core;
    }

    // ---- module isolation ----

    private static final class Boom extends Module {
        Boom() {
            super("boom", "Boom", "", Category.GENERAL, true);
        }

        @Override
        protected void onEnable() {
            listen(Events.TickEvent.class, e -> {
                throw new IllegalStateException("boom");
            });
        }
    }

    @Test
    public void failingModuleIsDisabledAfterRepeatedErrorsAndOthersKeepWorking() {
        FakePlatform p = new FakePlatform();
        SkytopCore core = new SkytopCore(p, tmp.getRoot().toPath());
        core.start();
        Boom boom = new Boom();
        core.modules().register(boom);
        core.modules().setEnabled("boom", false);
        core.modules().setEnabled("boom", true);
        assertTrue(boom.isEnabled());
        for (int i = 0; i < ModuleManager.MAX_FAILURES; i++) {
            core.events().post(new Events.TickEvent(i));
        }
        assertFalse(boom.isEnabled());
        // another module still reacts
        core.modules().setEnabled("alerts", true);
        core.alerts().keywords.add("hello");
        core.events().post(new Events.ChatEvent("well hello there", false));
        assertEquals(1, core.notifications().history().size() - countErrors(core));
        core.shutdown();
    }

    private static int countErrors(SkytopCore core) {
        return (int) core.notifications().history().stream()
                .filter(n -> n.level() == dev.heartbrokxn.skytop.core.notify.NotificationCenter.Level.ERROR).count();
    }

    @Test
    public void disabledModuleHoldsNoSubscriptions() {
        SkytopCore core = newCore(new FakePlatform());
        assertFalse("fresh install: nothing subscribes to chat", core.events().hasSubscribers(Events.ChatEvent.class));
        core.modules().setEnabled("slayer", true);
        core.modules().setEnabled("alerts", true);
        assertTrue(core.events().hasSubscribers(Events.ChatEvent.class));
        core.modules().setEnabled("slayer", false);
        core.modules().setEnabled("alerts", false);
        assertFalse(core.events().hasSubscribers(Events.ChatEvent.class));
        core.shutdown();
    }

    @Test
    public void alwaysOnModuleCannotBeDisabled() {
        SkytopCore core = newCore(new FakePlatform());
        assertFalse(core.modules().setEnabled("core", false));
        assertTrue(core.core().isEnabled());
        core.shutdown();
    }

    @Test
    public void hypixelOnlyBlocksOtherServers() {
        FakePlatform p = new FakePlatform();
        p.host = Optional.of("play.example.org");
        SkytopCore core = newCore(p);
        core.modules().setEnabled("alerts", true);
        core.alerts().keywords.add("hello");
        core.events().post(new Events.ChatEvent("hello", false));
        assertTrue(core.notifications().history().isEmpty());
        core.core().hypixelOnly.set(false);
        core.events().post(new Events.ChatEvent("hello", false));
        assertEquals(1, core.notifications().history().size());
        core.shutdown();
    }

    // ---- persistence round trip ----

    @Test
    public void settingsHudShortcutsAndWaypointsSurviveRestart() {
        FakePlatform p = new FakePlatform();
        SkytopCore a = newCore(p);
        a.bazaar().tracked.add("enchanted diamond");
        a.layouts().state("bazaar").setScalePercent(150);
        assertNull(a.layouts().create("pvp"));
        assertNull(a.shortcuts().add("Home", "/is", 72));
        assertNull(a.waypoints().store().set("Spawn", 1, 70, 2, 0xFF00FF00));
        a.modules().setEnabled("alerts", false);
        a.shutdown();

        SkytopCore b = newCore(p);
        assertEquals("ENCHANTED_DIAMOND", b.bazaar().tracked.get().get(0));
        assertEquals("pvp", b.layouts().activeName());
        assertEquals(150, b.layouts().state("bazaar").scalePercent());
        assertEquals(1, b.shortcuts().all().size());
        assertEquals("is", b.shortcuts().all().get(0).command());
        assertTrue(b.waypoints().store().find("spawn").isPresent());
        assertFalse(b.alerts().isEnabled());
        b.shutdown();
    }

    @Test
    public void resetAllRestoresDefaultsAndKeepsBackup() throws Exception {
        SkytopCore core = newCore(new FakePlatform());
        core.bazaar().tracked.add("ABC");
        core.modules().setEnabled("alerts", true);
        core.saveNow();
        Optional<Path> backup = core.resetAll();
        assertTrue(backup.isPresent());
        assertTrue(core.bazaar().tracked.get().isEmpty());
        assertFalse("reset returns to the all-off defaults", core.alerts().isEnabled());
        core.shutdown();
    }

    // ---- HUD ----

    @Test
    public void hudGeometryRoundTripAndClamping() {
        HudElementState s = new HudElementState();
        HudGeometry.place(s, 790, 590, 800, 600, 100, 40);
        assertEquals(HudAnchor.BOTTOM_RIGHT, s.anchor());
        int[] pos = HudGeometry.position(s, 800, 600, 100, 40);
        assertEquals(700, pos[0]);
        assertEquals(560, pos[1]);
        // smaller window keeps it in the corner
        int[] small = HudGeometry.position(s, 400, 300, 100, 40);
        assertEquals(300, small[0]);
        assertEquals(260, small[1]);
    }

    @Test
    public void layoutsCreateSwitchDeleteValidate() {
        LayoutManager lm = new LayoutManager();
        assertNotNull(lm.create("bad/name"));
        assertNull(lm.create("one"));
        assertNotNull(lm.create("ONE"));
        assertNull(lm.switchTo("default"));
        assertNull(lm.delete("one"));
        assertNotNull(lm.delete("default"));
    }

    @Test
    public void hudStateFromGarbageJsonKeepsDefaults() {
        HudElementState d = HudElementState.at(HudAnchor.CENTER, 3, 4);
        HudElementState s = HudElementState.fromJson(
                com.google.gson.JsonParser.parseString("{\"scale\":\"big\",\"x\":1e99,\"anchor\":\"NOPE\"}"), d);
        assertEquals(HudAnchor.CENTER, s.anchor());
        assertEquals(100, s.scalePercent());
        assertEquals(HudElementState.MAX_OFFSET, s.offsetX());
    }

    // ---- shortcuts ----

    @Test
    public void shortcutValidationAndCooldown() {
        AtomicLong clock = new AtomicLong(0);
        ShortcutManager m = new ShortcutManager(clock::get);
        assertNotNull(m.add("bad!", "is", 70));
        assertNotNull(m.add("ok", "", 70));
        assertNotNull(m.add("ok", "is\nhub", 70));
        assertNull(m.add("ok", "/warp hub", 70));
        assertNotNull(m.add("dup", "is", 70));
        assertEquals("warp hub", m.onKeyPress(70).orElseThrow());
        assertTrue(m.onKeyPress(70).isEmpty());
        clock.addAndGet(ShortcutManager.COOLDOWN_MS);
        assertTrue(m.onKeyPress(70).isPresent());
        assertTrue(m.onKeyPress(71).isEmpty());
    }

    // ---- Bazaar ----

    @Test
    public void bazaarParsesAndSurvivesBadEntries() {
        String json = "{\"success\":true,\"lastUpdated\":5,\"products\":{"
                + "\"ENCHANTED_DIAMOND\":{\"quick_status\":{\"buyPrice\":1600.5,\"sellPrice\":1500,\"buyVolume\":10,\"sellVolume\":20}},"
                + "\"BROKEN\":{\"quick_status\":{\"buyPrice\":\"x\"}},\"ODD\":5}}";
        BazaarData d = BazaarData.parse(json);
        assertEquals(1, d.size());
        BazaarData.Product p = d.find("enchanted diamond").orElseThrow();
        assertEquals(1600.5, p.instantBuy(), 0.0001);
        assertEquals(6.28, p.spreadPercent(), 0.01);
        assertTrue(BazaarData.parse("{\"success\":false}").isEmpty());
        assertTrue(BazaarData.parse("not json").isEmpty());
    }

    // ---- Slayer ----

    @Test
    public void slayerTracksQuestsAndFailures() {
        SlayerTracker t = new SlayerTracker();
        t.onChat("  SLAYER QUEST STARTED!", 0);
        t.onChat("   » Slay 1,500 Combat XP worth of Zombies.", 10);
        assertEquals(SlayerTracker.State.KILLING_MOBS, t.state());
        assertEquals(1500, t.xpNeeded());
        assertEquals("zombies", t.bossType());
        t.onChat("Slay the boss!", 20_000);
        assertEquals(SlayerTracker.State.BOSS_ACTIVE, t.state());
        t.onChat("   SLAYER QUEST COMPLETE!", 120_000);
        assertEquals(1, t.bossesKilled());
        assertEquals(120_000, t.lastQuestMillis());
        assertEquals(30.0, t.bossesPerHour(), 0.001);
        t.onChat("SLAYER QUEST STARTED!", 130_000);
        t.onChat("SLAYER QUEST FAILED!", 140_000);
        assertEquals(1, t.failures());
        assertEquals(SlayerTracker.State.IDLE, t.state());
        // a completion line with no quest running changes nothing
        t.onChat("SLAYER QUEST COMPLETE!", 150_000);
        assertEquals(1, t.bossesKilled());
    }

    // ---- Waypoints ----

    @Test
    public void waypointArrowsPointTheRightWay() {
        WaypointStore.Waypoint north = new WaypointStore.Waypoint("n", 0, 64, -100, 0);
        // yaw 180 faces north (-Z): target straight ahead
        assertEquals("↑", WaypointStore.arrow(0, 0, 180f, north));
        // facing south (yaw 0): target is behind
        assertEquals("↓", WaypointStore.arrow(0, 0, 0f, north));
        WaypointStore.Waypoint west = new WaypointStore.Waypoint("w", -100, 64, 0, 0);
        // facing south (yaw 0), west (-X) is on the right-hand side of the player
        assertEquals("→", WaypointStore.arrow(0, 0, 0f, west));
    }

    @Test
    public void waypointValidation() {
        WaypointStore s = new WaypointStore();
        assertNotNull(s.set("has space", 0, 0, 0, 0));
        assertNotNull(s.set("far", 99_000_000, 0, 0, 0));
        assertNull(s.set("Home", 1, 2, 3, 0));
        assertNull(s.set("home", 4, 5, 6, 0));
        assertEquals(1, s.all().size());
        assertEquals(4, s.find("HOME").orElseThrow().x());
    }

    @Test
    public void profileLinkValidatesUsername() {
        SkytopCore core = newCore(new FakePlatform());
        assertNull(core.profileViewer().linkFor("bad name!"));
        assertNull(core.profileViewer().linkFor("../x"));
        assertNotNull(core.profileViewer().linkFor("Steve_1"));
        core.shutdown();
    }
}
