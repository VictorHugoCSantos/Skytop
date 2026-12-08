package dev.heartbrokxn.skytop.core;

import static org.junit.Assert.*;

import dev.heartbrokxn.skytop.core.bazaar.*;
import dev.heartbrokxn.skytop.core.net.SecureHttp;
import dev.heartbrokxn.skytop.core.skyblock.FireSaleData;
import dev.heartbrokxn.skytop.core.skyblock.MayorData;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

public class FeedModulesTest {

    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    static final String ELECTION = "{\"success\":true,\"lastUpdated\":1700000000000,\"mayor\":{\"key\":\"diana\",\"name\":\"Diana\","
            + "\"perks\":[{\"name\":\"Lucky!\",\"description\":\"§7More luck\"},{\"name\":\"Pet XP\",\"description\":\"x\"}],"
            + "\"minister\":{\"key\":\"aatrox\",\"name\":\"Aatrox\",\"perk\":{\"name\":\"SLASHED Pricing\",\"description\":\"d\"}}},"
            + "\"current\":{\"year\":400,\"candidates\":[{\"key\":\"a\",\"name\":\"Cole\",\"perks\":[],\"votes\":300},"
            + "{\"key\":\"b\",\"name\":\"Finnegan\",\"perks\":[],\"votes\":100}]}}";

    static String sales(long start, long end) {
        return "{\"success\":true,\"sales\":[{\"item_id\":\"PET_SKIN_X\",\"start\":" + start + ",\"end\":" + end
                + ",\"amount\":500,\"price\":1500},{\"item_id\":\"BAD ID\",\"start\":1,\"end\":2},"
                + "{\"item_id\":\"OLD\",\"start\":5,\"end\":4}]}";
    }

    @Test public void mayorParsing() {
        MayorData d = MayorData.parse(ELECTION);
        assertEquals("Diana", d.mayor().name());
        assertEquals("Lucky!", d.mayor().perks().get(0).name());
        assertEquals("More luck", d.mayor().perks().get(0).description());
        assertEquals("Aatrox", d.minister().name());
        assertEquals(400, d.electionYear());
        assertEquals(400, d.totalVotes());
        for (String bad : new String[] {"", "[]", "{\"success\":false}", "{\"success\":true}", "{\"success\":true,\"mayor\":{}}"}) {
            try { MayorData.parse(bad); fail(bad); } catch (IllegalArgumentException ok) { /* expected */ }
        }
        // no election open: candidates absent is fine
        assertFalse(MayorData.parse("{\"success\":true,\"mayor\":{\"name\":\"Foxy\"}}").hasElection());
    }

    @Test public void fireSaleParsingSkipsBadEntries() {
        FireSaleData d = FireSaleData.parse(sales(10, 20));
        assertEquals(1, d.sales().size());
        assertEquals(FireSaleData.State.UPCOMING, d.sales().get(0).stateAt(5));
        assertEquals(FireSaleData.State.ACTIVE, d.sales().get(0).stateAt(10));
        assertEquals(FireSaleData.State.ENDED, d.sales().get(0).stateAt(20));
        try { FireSaleData.parse("{\"success\":true}"); fail(); } catch (IllegalArgumentException ok) { /* expected */ }
    }

    private SkytopCore core(FakePlatform p, String body) {
        return new SkytopCore(p, tmp.getRoot().toPath(), new SecureHttp(),
                (url, max) -> body.getBytes(StandardCharsets.UTF_8));
    }

    @Test public void mayorModuleOffDoesNothingAndOnLoads() {
        FakePlatform p = new FakePlatform();
        SkytopCore core = core(p, ELECTION);
        core.start();
        assertTrue(core.mayor().value().isEmpty());
        core.modules().setEnabled("mayor", true);
        core.mayor().tick(true);
        assertEquals("Diana", core.mayor().value().orElseThrow().mayor().name());
        assertTrue(core.mayor().lines().get(0).startsWith("Mayor: Diana"));
        assertTrue(core.mayor().lines().stream().anyMatch(l -> l.contains("75.0%")));
        assertTrue(core.cache().read("skyblock-election").isPresent());
        core.shutdown();
    }

    @Test public void fireSaleAnnouncesOnceAndSurvivesRestart() {
        FakePlatform p = new FakePlatform();
        p.now = 1_000_000;
        String body = sales(p.now + 600_000, p.now + 1_200_000);
        SkytopCore core = core(p, body);
        core.start();
        core.modules().setEnabled("firesale", true);
        core.fireSale().tick(true);
        core.fireSale().tick(true);
        long info = core.notifications().history().stream().filter(n -> n.title().equals("Fire Sale announced")).count();
        assertEquals(1, info);
        p.now += 700_000; // sale starts
        core.fireSale().tick(false);
        core.fireSale().tick(false);
        assertEquals(1, core.notifications().history().stream().filter(n -> n.title().equals("Fire Sale started")).count());
        core.saveNow();
        core.shutdown();

        SkytopCore again = core(p, body);
        again.start();
        again.modules().setEnabled("firesale", true);
        again.fireSale().tick(true);
        assertEquals("nothing repeated after restart", 0, again.notifications().history().size());
        assertTrue(again.fireSale().lines().get(0).startsWith("ACTIVE"));
        again.shutdown();
    }

    @Test public void feedFallsBackToLastGoodDataWhenDownloadFails() {
        FakePlatform p = new FakePlatform();
        boolean[] fail = {false};
        SkytopCore core = new SkytopCore(p, tmp.getRoot().toPath(), new SecureHttp(), (url, max) -> {
            if (fail[0]) throw new java.io.IOException("down");
            return ELECTION.getBytes(StandardCharsets.UTF_8);
        });
        core.start();
        core.modules().setEnabled("mayor", true);
        core.mayor().tick(true);
        fail[0] = true;
        p.now += 10L * 3_600_000L;
        core.mayor().tick(true);
        assertEquals("Diana", core.mayor().value().orElseThrow().mayor().name());
        assertTrue(core.mayor().status().stale());
        core.shutdown();
    }

    // ---- Bazaar detection framework ----

    @Test public void detectionIsInactiveWithoutVerifiedPatterns() {
        assertTrue("registry must stay empty until real samples exist or every entry has a matching sample",
                OrderPatterns.verified().stream().allMatch(pt -> pt.match(pt.sample()).isPresent()));
        OrderDetector none = new OrderDetector(List.of());
        assertFalse(none.active());
        assertTrue(none.detect("[Bazaar] anything at all").isEmpty());
    }

    @Test public void detectorMatchesOnlyExplicitPatterns() {
        OrderPattern p = new OrderPattern("test", OrderEvent.Kind.ORDER_FILLED,
                Pattern.compile("TEST (?<amount>[\\d,]+)x (?<item>.+) for (?<coins>[\\d,.]+)"), "TEST 1,000x Foo for 2.5");
        OrderDetector d = new OrderDetector(List.of(p));
        OrderEvent e = d.detect("§aTEST 1,000x Foo Bar for 2.5").orElseThrow();
        assertEquals("Foo Bar", e.itemName());
        assertEquals(1000, e.amount());
        assertTrue(d.detect("TEST nonsense").isEmpty());
    }

    @Test public void recorderIsLocalCappedFilteredAndClearable() {
        FakePlatform p = new FakePlatform();
        SkytopCore core = core(p, "{}");
        core.start();
        core.modules().setEnabled("bazaarorders", true);
        assertFalse(core.bazaarOrders().detectionActive());
        assertTrue(core.bazaarOrders().statusLine().startsWith("Inactive"));
        // recording is off by default: nothing is kept
        core.events().post(new dev.heartbrokxn.skytop.core.event.Events.ChatEvent("[Bazaar] hello", false));
        assertTrue(core.bazaarOrders().samples().isEmpty());
        core.bazaarOrders().recordSamples.set(true);
        core.events().post(new dev.heartbrokxn.skytop.core.event.Events.ChatEvent("unrelated chat", false));
        core.events().post(new dev.heartbrokxn.skytop.core.event.Events.ChatEvent("§6[Bazaar] Order Flipped!", false));
        core.events().post(new dev.heartbrokxn.skytop.core.event.Events.ChatEvent("§6[Bazaar] Order Flipped!", false));
        assertEquals(List.of("[Bazaar] Order Flipped!"), core.bazaarOrders().samples());
        for (int i = 0; i < 150; i++) {
            core.events().post(new dev.heartbrokxn.skytop.core.event.Events.ChatEvent("Bazaar line " + i, false));
        }
        assertEquals(SampleRecorder.MAX_LINES, core.bazaarOrders().samples().size());
        core.bazaarOrders().clearSamples();
        assertTrue(core.bazaarOrders().samples().isEmpty());
        assertTrue(core.cache().read(SampleRecorder.CACHE_NAME).isEmpty());
        core.shutdown();
    }
}
