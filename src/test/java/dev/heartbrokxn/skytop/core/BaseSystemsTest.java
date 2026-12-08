package dev.heartbrokxn.skytop.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.heartbrokxn.skytop.core.cache.CacheStore;
import dev.heartbrokxn.skytop.core.cache.CachedResource;
import dev.heartbrokxn.skytop.core.config.ConfigManager;
import dev.heartbrokxn.skytop.core.config.ConfigMigrations;
import dev.heartbrokxn.skytop.core.event.Events;
import dev.heartbrokxn.skytop.core.module.Module;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class BaseSystemsTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    // ---- first install ----

    @Test
    public void freshInstallHasEveryOptionalModuleOff() {
        SkytopCore core = new SkytopCore(new FakePlatform(), tmp.getRoot().toPath());
        core.start();
        for (Module m : core.modules().all()) {
            if (m.isAlwaysOn()) {
                continue;
            }
            assertFalse("module must start off: " + m.id(), m.isEnabled());
        }
        assertTrue(core.isFirstRun());
        core.shutdown();
    }

    @Test
    public void welcomeIsShownOnceAndOnlyAfterJoiningAWorld() {
        FakePlatform p = new FakePlatform();
        SkytopCore core = new SkytopCore(p, tmp.getRoot().toPath());
        core.start();
        assertTrue("nothing is said before joining", p.chat.isEmpty());
        core.events().post(new Events.ConnectionEvent(true, "mc.hypixel.net"));
        assertEquals(2, p.chat.size());
        assertTrue(p.chat.get(1).clickValue().equals("skytop dashboard"));
        core.events().post(new Events.ConnectionEvent(true, "mc.hypixel.net"));
        assertEquals("not repeated", 2, p.chat.size());
        core.saveNow();
        core.shutdown();

        FakePlatform p2 = new FakePlatform();
        SkytopCore again = new SkytopCore(p2, tmp.getRoot().toPath());
        again.start();
        again.events().post(new Events.ConnectionEvent(true, "mc.hypixel.net"));
        assertTrue("not repeated after a restart", p2.chat.isEmpty());
        assertFalse(again.isFirstRun());
        again.shutdown();
    }

    @Test
    public void choicesSurviveARestart() {
        SkytopCore core = new SkytopCore(new FakePlatform(), tmp.getRoot().toPath());
        core.start();
        core.modules().setEnabled("bazaar", true);
        core.bazaar().tracked.add("ENCHANTED_DIAMOND");
        core.shutdown();
        SkytopCore again = new SkytopCore(new FakePlatform(), tmp.getRoot().toPath());
        again.start();
        assertTrue(again.bazaar().isEnabled());
        assertFalse(again.slayer().isEnabled());
        assertEquals(1, again.bazaar().tracked.get().size());
        again.shutdown();
    }

    // ---- config migration ----

    @Test
    public void oldConfigIsUpgradedAndKeepsItsSettings() throws IOException {
        Path dir = tmp.getRoot().toPath();
        Files.writeString(dir.resolve("skytop.json"),
                "{\"schema\":1,\"modules\":{\"bazaar\":{\"enabled\":true,\"settings\":{}}},\"unknownFuture\":42}");
        SkytopCore core = new SkytopCore(new FakePlatform(), dir);
        core.start();
        assertTrue("an existing user's choice is kept", core.bazaar().isEnabled());
        assertFalse("and is not treated as a fresh install", core.isFirstRun());
        core.shutdown();
        JsonObject saved = JsonParser.parseString(Files.readString(dir.resolve("skytop.json"))).getAsJsonObject();
        assertEquals(ConfigManager.SCHEMA_VERSION, saved.get("schema").getAsInt());
    }

    @Test
    public void migrationStepsAreIdempotentAndHandleGarbageVersions() {
        JsonObject o = JsonParser.parseString("{\"schema\":\"x\"}").getAsJsonObject();
        assertEquals(1, ConfigMigrations.versionOf(o));
        ConfigMigrations.migrate(o, 2);
        assertEquals(2, o.get("schema").getAsInt());
        assertTrue(o.getAsJsonObject("meta").get("welcomed").getAsBoolean());
        ConfigMigrations.migrate(o, 2);
        assertEquals(2, o.get("schema").getAsInt());
        JsonObject future = JsonParser.parseString("{\"schema\":99,\"a\":1}").getAsJsonObject();
        ConfigMigrations.migrate(future, 2);
        assertEquals("newer files are never rewritten", 99, future.get("schema").getAsInt());
    }

    @Test
    public void newerConfigIsReadWithoutCrashing() throws IOException {
        Path dir = tmp.getRoot().toPath();
        Files.writeString(dir.resolve("skytop.json"), "{\"schema\":99,\"modules\":{}}");
        ConfigManager.LoadResult r = new ConfigManager(dir).load();
        assertEquals(ConfigManager.LoadResult.Source.FILE, r.source());
        assertTrue(r.note().contains("newer"));
    }

    // ---- cache store ----

    private CacheStore store(AtomicLong clock) {
        return new CacheStore(tmp.getRoot().toPath().resolve("cache"), clock::get);
    }

    @Test
    public void cacheRoundTripAndFreshness() throws IOException {
        AtomicLong now = new AtomicLong(1000);
        CacheStore c = store(now);
        c.write("items", "hello".getBytes(StandardCharsets.UTF_8), "https://example.test/x");
        CacheStore.Entry e = c.read("items").orElseThrow();
        assertEquals("hello", e.text());
        assertTrue(c.isFresh(e, 500));
        now.set(5000);
        assertFalse(c.isFresh(e, 500));
        assertEquals(1, c.list().size());
    }

    @Test
    public void tamperedOrTruncatedCacheIsDiscardedNotTrusted() throws IOException {
        AtomicLong now = new AtomicLong(1);
        CacheStore c = store(now);
        c.write("a", "good data".getBytes(StandardCharsets.UTF_8), "");
        Path data = c.directory().resolve("a.dat");
        Files.writeString(data, "evil data");
        assertTrue(c.read("a").isEmpty());
        assertFalse("bad entry removed", Files.exists(data));
        c.write("b", "x".getBytes(StandardCharsets.UTF_8), "");
        Files.writeString(c.directory().resolve("b.meta.json"), "{not json");
        assertTrue(c.read("b").isEmpty());
    }

    @Test
    public void cacheRejectsPathTricksInNames() {
        CacheStore c = store(new AtomicLong());
        for (String bad : new String[] {"../x", "a/b", "a\\b", "", ".hidden", "a..b/../c", "x".repeat(80)}) {
            try {
                c.read(bad);
                throw new AssertionError("accepted: " + bad);
            } catch (IllegalArgumentException expected) {
                // fine
            }
        }
    }

    @Test
    public void clearOnlyRemovesCacheNotSettings() throws IOException {
        Path dir = tmp.getRoot().toPath();
        Files.writeString(dir.resolve("skytop.json"), "{}");
        AtomicLong now = new AtomicLong();
        CacheStore c = store(now);
        c.write("a", new byte[] {1}, "");
        c.write("b", new byte[] {2}, "");
        assertEquals(2, c.clear());
        assertTrue(c.list().isEmpty());
        assertTrue(Files.exists(dir.resolve("skytop.json")));
    }

    // ---- cached resource ----

    private static String parseNumberList(String text) {
        if (!text.startsWith("OK:")) {
            throw new IllegalArgumentException("bad data");
        }
        return text.substring(3);
    }

    @Test
    public void freshCacheMeansNoRequest() throws Exception {
        AtomicLong now = new AtomicLong(0);
        AtomicInteger calls = new AtomicInteger();
        CachedResource<String> r = new CachedResource<>("res", "https://x.test/", 60_000, 1000, store(now),
                (u, m) -> {
                    calls.incrementAndGet();
                    return "OK:v1".getBytes(StandardCharsets.UTF_8);
                }, BaseSystemsTest::parseNumberList, now::get);
        assertEquals("v1", r.get(false, false).value().orElseThrow());
        assertEquals("v1", r.get(false, false).value().orElseThrow());
        now.set(30_000);
        assertEquals("v1", r.get(false, false).value().orElseThrow());
        assertEquals("only one download inside the refresh interval", 1, calls.get());
        now.set(61_000);
        r.get(false, false);
        assertEquals(2, calls.get());
    }

    @Test
    public void failureFallsBackToLastGoodDataAndBacksOff() throws Exception {
        AtomicLong now = new AtomicLong(0);
        AtomicInteger calls = new AtomicInteger();
        boolean[] fail = {false};
        CachedResource<String> r = new CachedResource<>("res", "https://x.test/", 1000, 1000, store(now),
                (u, m) -> {
                    calls.incrementAndGet();
                    if (fail[0]) {
                        throw new IOException("down");
                    }
                    return "OK:good".getBytes(StandardCharsets.UTF_8);
                }, BaseSystemsTest::parseNumberList, now::get);
        r.get(false, false);
        fail[0] = true;
        now.set(5000);
        CachedResource.Result<String> res = r.get(false, false);
        assertEquals("last good copy is shown", "good", res.value().orElseThrow());
        assertTrue(res.stale());
        int after = calls.get();
        r.get(false, false);
        r.get(false, false);
        assertEquals("no hammering during back-off", after, calls.get());
        now.set(5000 + 61_000);
        r.get(false, false);
        assertEquals(after + 1, calls.get());
    }

    @Test
    public void invalidDownloadNeverOverwritesGoodCache() throws Exception {
        AtomicLong now = new AtomicLong(0);
        boolean[] garbage = {false};
        CacheStore s = store(now);
        CachedResource<String> r = new CachedResource<>("res", "https://x.test/", 1000, 1000, s,
                (u, m) -> (garbage[0] ? "<html>captive portal</html>" : "OK:good").getBytes(StandardCharsets.UTF_8),
                BaseSystemsTest::parseNumberList, now::get);
        r.get(false, false);
        garbage[0] = true;
        now.set(5000);
        assertEquals("good", r.get(true, true).value().orElseThrow());
        assertEquals("OK:good", s.read("res").orElseThrow().text());
    }

    @Test
    public void noCacheAndNoNetworkGivesAnHonestEmptyResult() {
        AtomicLong now = new AtomicLong(0);
        CachedResource<String> r = new CachedResource<>("res", "https://x.test/", 1000, 1000, store(now),
                (u, m) -> {
                    throw new IOException("offline");
                }, BaseSystemsTest::parseNumberList, now::get);
        CachedResource.Result<String> res = r.get(false, false);
        assertFalse(res.ok());
        assertFalse(res.message().isEmpty());
    }

    @Test
    public void loadCachedNeverUsesTheNetwork() throws Exception {
        AtomicLong now = new AtomicLong(0);
        AtomicInteger calls = new AtomicInteger();
        CacheStore s = store(now);
        s.write("res", "OK:disk".getBytes(StandardCharsets.UTF_8), "");
        CachedResource<String> r = new CachedResource<>("res", "https://x.test/", 1000, 1000, s,
                (u, m) -> {
                    calls.incrementAndGet();
                    return new byte[0];
                }, BaseSystemsTest::parseNumberList, now::get);
        assertEquals("disk", r.loadCached().value().orElseThrow());
        assertEquals(0, calls.get());
    }
}
