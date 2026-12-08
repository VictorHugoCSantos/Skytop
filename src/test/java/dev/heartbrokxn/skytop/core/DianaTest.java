package dev.heartbrokxn.skytop.core;

import static org.junit.Assert.*;

import dev.heartbrokxn.skytop.core.diana.*;
import dev.heartbrokxn.skytop.core.event.Events;
import dev.heartbrokxn.skytop.core.net.SecureHttp;
import dev.heartbrokxn.skytop.core.skyblock.BazaarData;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.charset.StandardCharsets;
import java.util.List;

public class DianaTest {

    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    static DianaMessage msg(String line) {
        return DianaMessages.parse(line).orElseThrow(() -> new AssertionError("not parsed: " + line));
    }

    @Test public void parsesRealisticChatLines() {
        assertEquals(new DianaMessage.BurrowDug(1, 4, false), msg("You dug out a Griffin Burrow! (1/4)"));
        assertEquals(new DianaMessage.BurrowDug(8, 8, true), msg("You finished the Griffin burrow chain! (8/8)"));
        DianaMessage.MobSpawn m = (DianaMessage.MobSpawn) msg("Uh oh! You dug out a Minos Inquisitor!");
        assertEquals(DianaCreature.MINOS_INQUISITOR, m.creature());
        assertEquals(DianaCreature.MINOTAUR, ((DianaMessage.MobSpawn) msg("Oh! You dug out a Minotaur!")).creature());
        assertEquals(new DianaMessage.Coins(1000), msg("Wow! You dug out 1,000 coins!"));
        assertEquals(new DianaMessage.TreasureItem("Griffin Feather"), msg("RARE DROP! You dug out a Griffin Feather!"));
        assertEquals(new DianaMessage.MobDrop("Daedalus Stick", 483), msg("RARE DROP! Daedalus Stick (+483 ✯ Magic Find)"));
        assertEquals(new DianaMessage.MobDrop("Crown of Greed", 0), msg("RARE DROP! Crown of Greed"));
        assertTrue(msg("Follow the arrows to find the treasure!") instanceof DianaMessage.FollowArrows);
        assertTrue(msg("The mythological ritual isn't active!") instanceof DianaMessage.RitualInactive);
        assertNull(((DianaMessage.MobSpawn) msg("Woah! You dug out a Brand New Beast!")).creature());
    }

    @Test public void ignoresUnrelatedOrMalformedLines() {
        for (String l : new String[] {"", "hello", "You dug out a Griffin Burrow! (9/4)", "You dug out a Griffin Burrow! (0/4)",
                "You dug out a Griffin Burrow!", "Wow! You dug out lots of coins!", "RARE DROP! You dug out"}) {
            assertTrue("should not parse: " + l, DianaMessages.parse(l).isEmpty());
        }
        assertTrue(DianaMessages.parse(null).isEmpty());
        assertTrue(DianaMessages.parse("x".repeat(500)).isEmpty());
    }

    @Test public void trackerFollowsAChainAndCounters() {
        DianaTracker t = new DianaTracker();
        long now = 10_000;
        t.apply(msg("You dug out a Griffin Burrow! (1/3)"), now);
        assertEquals(1, t.chainStep(now));
        assertEquals(3, t.chainTotal(now));
        t.apply(msg("Oh! You dug out a Harpy!"), now);
        t.apply(msg("Oh! You dug out a Harpy!"), now);
        List<DianaTracker.Notice> n = t.apply(msg("Uh oh! You dug out a Sphinx!"), now);
        assertEquals(1, n.size());
        assertEquals(DianaTracker.Notice.Kind.RARE_MOB, n.get(0).kind());
        assertTrue("since count reported", n.get(0).text().startsWith("2 "));
        assertEquals(0, t.total().since(DianaCreature.SPHINX));
        t.apply(msg("Oh! You dug out a Harpy!"), now);
        assertEquals(1, t.total().since(DianaCreature.SPHINX));
        assertEquals(3, t.total().mobs(DianaCreature.HARPY));
        n = t.apply(msg("You finished the Griffin burrow chain! (3/3)"), now);
        assertEquals(DianaTracker.Notice.Kind.CHAIN_DONE, n.get(0).kind());
        assertEquals(0, t.chainStep(now));
        assertEquals(2, t.total().burrows());
        assertEquals(1, t.total().chains());
    }

    @Test public void chainExpires() {
        DianaTracker t = new DianaTracker();
        t.apply(msg("You dug out a Griffin Burrow! (2/5)"), 1_000);
        assertEquals(2, t.chainStep(1_000 + DianaTracker.CHAIN_EXPIRE_MS - 1));
        assertEquals(0, t.chainStep(1_000 + DianaTracker.CHAIN_EXPIRE_MS));
    }

    @Test public void dropsCoinsAndProfitUsePricesOnlyWhenKnown() {
        DianaTracker t = new DianaTracker();
        t.apply(msg("Wow! You dug out 2,500 coins!"), 1);
        t.apply(msg("RARE DROP! You dug out a Griffin Feather!"), 1);
        t.apply(msg("RARE DROP! You dug out a Griffin Feather!"), 1);
        t.apply(msg("RARE DROP! Crown of Greed"), 1);
        t.apply(msg("RARE DROP! Enchanted Book (Chimera 1) (+566 ✯ Magic Find)"), 1);
        assertEquals(2, t.session().drop("Griffin Feather"));
        assertEquals(1, t.session().drop("Chimera"));
        BazaarData bz = BazaarData.parse("{\"success\":true,\"products\":{\"GRIFFIN_FEATHER\":{\"quick_status\":{\"buyPrice\":10000,\"sellPrice\":9000,\"buyVolume\":5,\"sellVolume\":5}}}}");
        DianaTracker.Profit p = t.profit(t.session(), bz);
        assertEquals(2500, p.coins());
        assertEquals(18_000, p.itemValue(), 0.001);
        assertEquals(2, p.unpricedItems());
        DianaTracker.Profit none = t.profit(t.session(), BazaarData.empty());
        assertEquals(0, none.pricedKinds());
        assertEquals(4, none.unpricedItems());
    }

    @Test public void persistenceRoundTripAndBadData() {
        DianaTracker a = new DianaTracker();
        a.apply(msg("You dug out a Griffin Burrow! (1/2)"), 1);
        a.apply(msg("Oh! You dug out a Minotaur!"), 1);
        a.apply(msg("RARE DROP! Daedalus Stick (+1 ✯ Magic Find)"), 1);
        DianaTracker b = new DianaTracker();
        b.fromJson(a.toJson());
        assertEquals(1, b.total().burrows());
        assertEquals(1, b.total().mobs(DianaCreature.MINOTAUR));
        assertEquals(1, b.total().drop("Daedalus Stick"));
        assertEquals("session is not persisted", 0, b.session().burrows());
        b.fromJson(new com.google.gson.JsonPrimitive("junk"));
        assertEquals(0, b.total().burrows());
        b.fromJson(com.google.gson.JsonParser.parseString("{\"total\":{\"burrows\":-5,\"mobs\":{\"NOPE\":3,\"HARPY\":\"x\"},\"drops\":{\"A\":-1}}}"));
        assertEquals(0, b.total().burrows());
        assertEquals(0, b.total().mobs(DianaCreature.HARPY));
        assertTrue(b.total().drops().isEmpty());
    }

    @Test public void sessionResetKeepsTotals() {
        DianaTracker t = new DianaTracker();
        t.apply(msg("You dug out a Griffin Burrow! (1/2)"), 5);
        t.resetSession();
        assertEquals(0, t.session().burrows());
        assertEquals(1, t.total().burrows());
        t.resetAll();
        assertEquals(0, t.total().burrows());
    }

    @Test public void burrowsPerHourNeedsEnoughData() {
        DianaTracker t = new DianaTracker();
        assertEquals(-1, t.burrowsPerHour(1), 0);
        t.apply(msg("You dug out a Griffin Burrow! (1/9)"), 1_000);
        t.apply(msg("You dug out a Griffin Burrow! (2/9)"), 2_000);
        assertEquals(-1, t.burrowsPerHour(30_000), 0);
        assertEquals(2 * 3_600_000.0 / (3_601_000 - 1_000), t.burrowsPerHour(3_601_000), 0.001);
    }

    // ---- particles ----

    static Events.ParticleEvent p(String type, float dx, float dy, float dz, float speed, int count) {
        return new Events.ParticleEvent(type, 10.5, 71.0, -20.5, dx, dy, dz, speed, count);
    }

    @Test public void particleClassification() {
        assertEquals(BurrowParticles.Kind.START, BurrowParticles.classify(p("enchanted_hit", 0.5f, 0.1f, 0.5f, 0.01f, 4)).orElseThrow());
        assertEquals(BurrowParticles.Kind.MOB, BurrowParticles.classify(p("crit", 0.5f, 0.1f, 0.5f, 0.01f, 3)).orElseThrow());
        assertEquals(BurrowParticles.Kind.TREASURE, BurrowParticles.classify(p("dripping_lava", 0.35f, 0.1f, 0.35f, 0.01f, 2)).orElseThrow());
        assertEquals(BurrowParticles.Kind.ENCHANT_MARKER, BurrowParticles.classify(p("enchant", 0.5f, 0.4f, 0.5f, 0.05f, 5)).orElseThrow());
        assertTrue(BurrowParticles.classify(p("crit", 0.5f, 0.1f, 0.5f, 0.01f, 9)).isEmpty());
        assertTrue(BurrowParticles.classify(p("flame", 0.5f, 0.1f, 0.5f, 0.01f, 3)).isEmpty());
    }

    @Test public void burrowMapNeedsMarkerAndTypeAndExpires() {
        BurrowMap map = new BurrowMap();
        map.accept(BurrowParticles.Kind.TREASURE, 10.5, 71, -20.5, 1000);
        assertTrue(map.burrows(1000, 0, 70, 0).isEmpty());
        map.accept(BurrowParticles.Kind.ENCHANT_MARKER, 10.5, 71, -20.5, 1100);
        var list = map.burrows(1200, 10, 70, -20);
        assertEquals(1, list.size());
        assertEquals(BurrowType.TREASURE, list.get(0).type());
        assertEquals(70, list.get(0).y());
        assertTrue(map.burrows(1100 + BurrowMap.EXPIRE_MS + 1, 10, 70, -20).isEmpty());
        map.accept(BurrowParticles.Kind.MOB, 0.5, 71, 0.5, 5000);
        map.accept(BurrowParticles.Kind.ENCHANT_MARKER, 0.5, 71, 0.5, 5000);
        assertTrue(map.removeNearest(1, 70, 1, 4));
        assertFalse(map.removeNearest(1, 70, 1, 4));
    }

    // ---- sphinx ----

    @Test public void sphinxHelperOnlyAnswersKnownQuestions() {
        SphinxHelper h = new SphinxHelper();
        assertTrue(h.onChat("A) Slime").isEmpty());
        assertTrue(h.onChat("Which of these is NOT a pet?").isEmpty());
        assertTrue(h.onChat("  A) Wolf").isEmpty());
        assertEquals("Sphinx answer: B) Slime", h.onChat("  B) Slime").orElseThrow());
        assertTrue(h.onChat("  C) Slime").isEmpty());
        assertTrue(h.onChat("An unknown question?").isEmpty());
    }

    // ---- module ----

    private SkytopCore core(FakePlatform p) {
        String election = "{\"success\":true,\"lastUpdated\":1,\"mayor\":{\"key\":\"diana\",\"name\":\"Diana\","
                + "\"perks\":[{\"name\":\"Mythological Ritual\",\"description\":\"d\"}]}}";
        return new SkytopCore(p, tmp.getRoot().toPath(), new SecureHttp(),
                (url, max) -> election.getBytes(StandardCharsets.UTF_8));
    }

    @Test public void moduleIsOffByDefaultAndIgnoresChat() {
        FakePlatform p = new FakePlatform();
        SkytopCore core = core(p);
        core.start();
        assertFalse(core.diana().isEnabled());
        core.events().post(new Events.ChatEvent("You dug out a Griffin Burrow! (1/4)", false));
        assertEquals(0, core.diana().tracker().total().burrows());
        core.shutdown();
    }

    @Test public void moduleHuntsWithRitualAndSpade() {
        FakePlatform p = new FakePlatform();
        SkytopCore core = core(p);
        core.start();
        core.modules().setEnabled("diana", true);
        var d = core.diana();
        assertFalse(d.hunting());
        d.tick(true);
        assertTrue("election data lists the ritual", d.ritualInData());
        assertTrue(d.ritualActive());
        assertFalse("needs spade", d.hunting());
        p.hotbar = List.of("", "Ancestral Spade", "");
        for (long tick = 20; tick <= 20; tick++) {
            core.events().post(new Events.TickEvent(tick));
        }
        assertTrue(d.spadeInHotbar());
        assertTrue(d.hunting());
        core.events().post(new Events.ChatEvent("The mythological ritual isn't active!", false));
        assertFalse("game said off", d.ritualActive());
        core.events().post(new Events.ChatEvent("You dug out a Griffin Burrow! (1/4)", false));
        assertTrue("a dig proves it is on", d.ritualActive());
        d.assumeRitualActive.set(true);
        assertTrue(d.ritualActive());
        core.shutdown();
    }

    @Test public void moduleCountsAlertsAndPersists() {
        FakePlatform p = new FakePlatform();
        SkytopCore core = core(p);
        core.start();
        core.modules().setEnabled("diana", true);
        core.events().post(new Events.ChatEvent("You dug out a Griffin Burrow! (1/4)", false));
        core.events().post(new Events.ChatEvent("Uh oh! You dug out a King Minos!", false));
        core.events().post(new Events.ChatEvent("RARE DROP! Shimmering Wool (+100 ✯ Magic Find)", false));
        assertEquals(1, core.diana().tracker().session().mobs(DianaCreature.KING_MINOS));
        assertEquals(2, core.notifications().history().size());
        core.diana().alertRareMob.set(false);
        core.events().post(new Events.ChatEvent("Uh oh! You dug out a Sphinx!", false));
        assertEquals("alert switch respected", 2, core.notifications().history().size());
        core.saveNow();
        core.shutdown();

        SkytopCore again = core(new FakePlatform());
        again.start();
        assertEquals(1, again.diana().tracker().total().mobs(DianaCreature.KING_MINOS));
        assertEquals(1, again.diana().tracker().total().drop("Shimmering Wool"));
        assertEquals(0, again.diana().tracker().session().burrows());
        assertTrue("module state is saved too", again.diana().isEnabled());
        again.shutdown();
    }

    @Test public void moduleHudStaysQuietWhenIdleAndShowsDataWhenActive() {
        FakePlatform p = new FakePlatform();
        SkytopCore core = core(p);
        core.start();
        core.modules().setEnabled("diana", true);
        var specs = core.diana().hudElements();
        assertEquals(4, specs.size());
        assertTrue(specs.get(0).lines().isEmpty());
        core.events().post(new Events.ChatEvent("You dug out a Griffin Burrow! (2/4)", false));
        core.events().post(new Events.ChatEvent("Oh! You dug out a Minotaur!", false));
        assertTrue(specs.get(0).lines().stream().anyMatch(l -> l.contains("2/4")));
        assertTrue(specs.get(1).lines().stream().anyMatch(l -> l.contains("Minotaur")));
        assertTrue("no particle source means no burrow panel", specs.get(3).lines().isEmpty());
        core.events().post(p("enchant", 0.5f, 0.4f, 0.5f, 0.05f, 5));
        core.events().post(p("crit", 0.5f, 0.1f, 0.5f, 0.01f, 3));
        p.pos = java.util.Optional.of(new dev.heartbrokxn.skytop.core.platform.PlatformApi.PlayerPos(10, 70, -20, 0, 0));
        assertEquals(2, specs.get(3).lines().size());
        core.shutdown();
    }
}
