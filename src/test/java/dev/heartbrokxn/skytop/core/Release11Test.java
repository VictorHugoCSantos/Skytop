package dev.heartbrokxn.skytop.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import dev.heartbrokxn.skytop.core.event.Events;
import dev.heartbrokxn.skytop.core.hud.HudElementSpec;
import dev.heartbrokxn.skytop.core.platform.PlatformApi;
import dev.heartbrokxn.skytop.core.skyblock.BazaarData;
import dev.heartbrokxn.skytop.core.skyblock.FlipTracker;
import dev.heartbrokxn.skytop.core.util.Text;

import com.google.gson.JsonParser;
import java.util.List;
import java.util.Optional;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class Release11Test {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    // ---- number parsing ----

    @Test
    public void parseCompactAcceptsPlainAndSuffixedNumbers() {
        assertEquals(1500, Text.parseCompact("1500"), 0);
        assertEquals(1500, Text.parseCompact("1.5k"), 1e-9);
        assertEquals(2_000_000, Text.parseCompact("2M"), 1e-6);
        assertEquals(3.2e9, Text.parseCompact("3.2b"), 1);
    }

    @Test
    public void parseCompactRejectsGarbage() {
        for (String bad : new String[] {"", "  ", "abc", "-5", "1e9", "1,000", "NaN", "Infinity", "1.2.3", "k", "1kk",
                "9".repeat(40)}) {
            assertTrue("should reject: " + bad, Double.isNaN(Text.parseCompact(bad)));
        }
        assertTrue(Double.isNaN(Text.parseCompact(null)));
    }

    // ---- flip tracker ----

    @Test
    public void flipProfitUsesAverageCostAndTax() {
        FlipTracker t = new FlipTracker();
        assertTrue(t.buy("ENCHANTED_DIAMOND", 100, 1000).ok());
        assertTrue(t.buy("enchanted diamond", 100, 1200).ok()); // same item, different spelling
        assertEquals(200, t.held("ENCHANTED_DIAMOND"));
        FlipTracker.Result r = t.sell("ENCHANTED_DIAMOND", 100, 1500, 1.25);
        assertTrue(r.ok());
        // revenue 100*1500*0.9875 = 148125; cost 100*1100 = 110000
        assertEquals(38125, r.profit(), 1e-6);
        assertEquals(100, t.held("ENCHANTED_DIAMOND"));
        assertEquals(1, t.sessionSales());
        assertEquals(110000, t.investedCost(), 1e-6);
    }

    @Test
    public void flipCanLoseMoneyAndFullySellingClearsHolding() {
        FlipTracker t = new FlipTracker();
        t.buy("A", 10, 100);
        FlipTracker.Result r = t.sell("A", 10, 90, 0);
        assertTrue(r.ok());
        assertEquals(-100, r.profit(), 1e-9);
        assertEquals(0, t.heldItems());
        assertEquals(0, t.investedCost(), 0);
    }

    @Test
    public void flipRejectsInvalidTrades() {
        FlipTracker t = new FlipTracker();
        assertFalse(t.buy("A", 0, 10).ok());
        assertFalse(t.buy("A", -3, 10).ok());
        assertFalse(t.buy("A", 1, Double.NaN).ok());
        assertFalse(t.buy("A", 1, Double.POSITIVE_INFINITY).ok());
        assertFalse(t.buy("A", 1, 0).ok());
        assertFalse(t.buy("", 1, 10).ok());
        assertFalse(t.sell("A", 1, 10, 1).ok()); // nothing held
        t.buy("A", 5, 10);
        assertFalse(t.sell("A", 6, 10, 1).ok()); // more than held
        assertEquals(5, t.held("A"));
        assertEquals(0, t.sessionSales());
    }

    @Test
    public void flipHoldingsAreBounded() {
        FlipTracker t = new FlipTracker();
        for (int i = 0; i < FlipTracker.MAX_ITEMS; i++) {
            assertTrue(t.buy("ITEM_" + i, 1, 1).ok());
        }
        assertFalse(t.buy("ONE_TOO_MANY", 1, 1).ok());
        assertTrue(t.buy("ITEM_0", 1, 1).ok()); // existing item still fine
    }

    @Test
    public void flipSurvivesSaveAndLoadAndToleratesGarbage() {
        FlipTracker a = new FlipTracker();
        a.buy("A", 10, 100);
        a.buy("B", 4, 50);
        a.sell("A", 5, 200, 1.25);
        FlipTracker b = new FlipTracker();
        b.fromJson(a.toJson());
        assertEquals(5, b.held("A"));
        assertEquals(4, b.held("B"));
        assertEquals(a.allTimeProfit(), b.allTimeProfit(), 1e-9);
        assertEquals(0, b.sessionSales()); // session is not persisted

        FlipTracker c = new FlipTracker();
        c.fromJson(JsonParser.parseString(
                "{\"allTimeProfit\":\"x\",\"holdings\":[1,{},{\"item\":\"A\",\"quantity\":-5,\"totalCost\":1},"
                        + "{\"item\":\"OK\",\"quantity\":3,\"totalCost\":9e999},{\"item\":\"G\",\"quantity\":2,\"totalCost\":8}]}"));
        assertEquals(2, c.held("G"));
        assertEquals(0, c.held("A"));
        c.fromJson(JsonParser.parseString("[1,2,3]"));
        assertEquals(0, c.heldItems());
    }

    @Test
    public void flipTaxIsClampedAndResetWorks() {
        FlipTracker t = new FlipTracker();
        t.buy("A", 1, 100);
        FlipTracker.Result r = t.sell("A", 1, 100, 9999); // absurd tax is clamped to 50%
        assertEquals(-50, r.profit(), 1e-9);
        t.resetSession();
        assertEquals(0, t.sessionProfit(), 0);
        assertEquals(-50, t.allTimeProfit(), 1e-9);
        t.resetAll();
        assertEquals(0, t.allTimeProfit(), 0);
    }

    // ---- bazaar module: cache and persistence ----

    private static String bazaarJson(double buy) {
        return "{\"success\":true,\"lastUpdated\":1,\"products\":{\"ENCHANTED_DIAMOND\":{\"quick_status\":"
                + "{\"buyPrice\":" + buy + ",\"sellPrice\":1400,\"buyVolume\":10,\"sellVolume\":10}}}}";
    }

    private static List<String> lines(HudElementSpec spec) {
        return spec.lines();
    }

    @Test
    public void bazaarHudReusesLinesUntilSomethingChanges() throws Exception {
        FakePlatform p = new FakePlatform();
        SkytopCore core = new SkytopCore(p, tmp.getRoot().toPath());
        core.start();
        core.bazaar().tracked.add("ENCHANTED_DIAMOND");
        HudElementSpec spec = core.bazaar().hudElements().get(0);
        List<String> first = lines(spec);
        assertSame("same data -> same list instance", first, lines(spec));
        // inject a snapshot through the public parser path used by refreshNow
        java.lang.reflect.Field f = core.bazaar().getClass().getDeclaredField("data");
        f.setAccessible(true);
        f.set(core.bazaar(), BazaarData.parse(bazaarJson(1600)));
        List<String> second = lines(spec);
        assertNotSame(first, second);
        assertTrue(second.get(1).contains("1.6K"));
        assertSame(second, lines(spec));
        core.bazaar().showSpread.set(false);
        assertNotSame(second, lines(spec));
        core.shutdown();
    }

    @Test
    public void flipDataPersistsThroughTheConfigFile() {
        FakePlatform p = new FakePlatform();
        SkytopCore core = new SkytopCore(p, tmp.getRoot().toPath());
        core.start();
        core.bazaar().flips().buy("ENCHANTED_DIAMOND", 7, 1000);
        core.saveNow();
        core.shutdown();
        SkytopCore again = new SkytopCore(new FakePlatform(), tmp.getRoot().toPath());
        again.start();
        assertEquals(7, again.bazaar().flips().held("ENCHANTED_DIAMOND"));
        assertEquals(0, again.bazaar().flips().sessionSales());
        again.shutdown();
    }

    @Test
    public void flipHudHidesWhenNothingRecordedAndShowsAfterATrade() {
        FakePlatform p = new FakePlatform();
        SkytopCore core = new SkytopCore(p, tmp.getRoot().toPath());
        core.start();
        HudElementSpec flip = core.bazaar().hudElements().get(1);
        assertTrue(lines(flip).isEmpty());
        core.bazaar().flips().buy("A", 2, 10);
        assertFalse(lines(flip).isEmpty());
        core.shutdown();
    }

    // ---- inventory warning ----

    private int warnings(SkytopCore core) {
        return (int) core.notifications().history().stream().filter(n -> n.title().contains("Inventory")).count();
    }

    @Test
    public void inventoryWarningFiresOnceAndRearmsWhenSpaceIsFreed() {
        FakePlatform p = new FakePlatform();
        SkytopCore core = new SkytopCore(p, tmp.getRoot().toPath());
        core.start();
        core.modules().setEnabled("invwarn", true);
        p.inventory = Optional.of(new PlatformApi.InventoryUsage(20, 36));
        core.events().post(new Events.TickEvent(20));
        assertEquals(0, warnings(core));
        p.inventory = Optional.of(new PlatformApi.InventoryUsage(33, 36)); // 91%
        core.events().post(new Events.TickEvent(40));
        core.events().post(new Events.TickEvent(60));
        assertEquals("only once while it stays full", 1, warnings(core));
        p.now += 121_000;
        core.events().post(new Events.TickEvent(80));
        assertEquals("repeats after the repeat interval", 2, warnings(core));
        p.inventory = Optional.of(new PlatformApi.InventoryUsage(10, 36));
        core.events().post(new Events.TickEvent(100));
        p.inventory = Optional.of(new PlatformApi.InventoryUsage(36, 36));
        core.events().post(new Events.TickEvent(120));
        assertEquals("rearmed after dropping below the threshold", 3, warnings(core));
        core.shutdown();
    }

    @Test
    public void inventoryWarningIgnoresOffTicksUnknownInventoryAndNonHypixel() {
        FakePlatform p = new FakePlatform();
        SkytopCore core = new SkytopCore(p, tmp.getRoot().toPath());
        core.start();
        core.modules().setEnabled("invwarn", true);
        p.inventory = Optional.of(new PlatformApi.InventoryUsage(36, 36));
        core.events().post(new Events.TickEvent(7)); // not a check tick
        assertEquals(0, warnings(core));
        p.inventory = Optional.empty();
        core.events().post(new Events.TickEvent(20));
        p.inventory = Optional.of(new PlatformApi.InventoryUsage(5, 0)); // nonsense total
        core.events().post(new Events.TickEvent(40));
        assertEquals(0, warnings(core));
        p.inventory = Optional.of(new PlatformApi.InventoryUsage(36, 36));
        p.host = Optional.of("example.org");
        core.events().post(new Events.TickEvent(60));
        assertEquals("hypixel-only by default", 0, warnings(core));
        core.shutdown();
    }
}
