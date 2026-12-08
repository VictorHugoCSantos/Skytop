package dev.heartbrokxn.skytop.core;

import static org.junit.Assert.*;

import dev.heartbrokxn.skytop.core.cache.CacheStore;
import dev.heartbrokxn.skytop.core.log.Redactor;
import dev.heartbrokxn.skytop.core.net.SecureHttp;
import dev.heartbrokxn.skytop.core.profile.ApiKeyStore;
import dev.heartbrokxn.skytop.core.profile.LevelTables;
import dev.heartbrokxn.skytop.core.profile.Nbt;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Member;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Profile;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Profiles;
import dev.heartbrokxn.skytop.core.profile.ProfileParser;
import dev.heartbrokxn.skytop.core.profile.ProfileSections;
import dev.heartbrokxn.skytop.core.profile.ProfileService;
import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPOutputStream;

/** Parser, level tables, key storage and loading logic of the in-game profile viewer (no network, no game). */
public class ProfileViewerTest {

    static final String UUID = "0123456789abcdef0123456789abcdef";
    static final String KEY = "11111111-2222-3333-4444-555555555555";

    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private final ScheduledExecutorService pool = Executors.newSingleThreadScheduledExecutor();

    @After public void tearDown() {
        pool.shutdownNow();
        Redactor.forgetSecret(KEY);
    }

    // ---- fixtures ----

    /** One gzip+base64 NBT blob holding a list "i" of items. */
    static String blob(String... idNameCount) throws IOException {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(raw))) {
            out.writeByte(10);
            out.writeUTF("");
            out.writeByte(9);
            out.writeUTF("i");
            out.writeByte(10);
            out.writeInt(idNameCount.length / 3);
            for (int i = 0; i < idNameCount.length; i += 3) {
                out.writeByte(1);
                out.writeUTF("Count");
                out.writeByte(Byte.parseByte(idNameCount[i + 2]));
                out.writeByte(10);
                out.writeUTF("tag");
                out.writeByte(10);
                out.writeUTF("ExtraAttributes");
                out.writeByte(8);
                out.writeUTF("id");
                out.writeUTF(idNameCount[i]);
                out.writeByte(0);
                out.writeByte(10);
                out.writeUTF("display");
                out.writeByte(8);
                out.writeUTF("Name");
                out.writeUTF(idNameCount[i + 1]);
                out.writeByte(0);
                out.writeByte(0);
                out.writeByte(0);
            }
            out.writeByte(0);
        }
        return Base64.getEncoder().encodeToString(raw.toByteArray());
    }

    static String profilesJson() throws IOException {
        return "{\"success\":true,\"profiles\":["
                + "{\"profile_id\":\"p1\",\"cute_name\":\"Apple\",\"selected\":false,\"game_mode\":\"ironman\","
                + "\"banking\":{\"balance\":1500000.5},\"members\":{\"" + UUID + "\":{}}},"
                + "{\"profile_id\":\"p2\",\"cute_name\":\"Banana\",\"selected\":true,\"banking\":{\"balance\":2500000},"
                + "\"members\":{\"" + UUID + "\":{"
                + "\"currencies\":{\"coin_purse\":12345.5,\"essence\":{\"WITHER\":{\"current\":120},\"ICE\":{\"current\":5}}},"
                + "\"profile\":{\"first_join\":1500000000000,\"cookie_buff_active\":true,\"bank_account\":99},"
                + "\"leveling\":{\"experience\":23456},"
                + "\"fairy_soul\":{\"total_collected\":187},"
                + "\"player_data\":{\"experience\":{\"SKILL_FARMING\":60,\"SKILL_MINING\":10,\"SKILL_COMBAT\":\"bad\"}},"
                + "\"slayer\":{\"slayer_bosses\":{\"zombie\":{\"xp\":250,\"boss_kills_tier_0\":10,\"boss_kills_tier_1\":3},"
                + "\"vampire\":{\"xp\":30}}},"
                + "\"dungeons\":{\"dungeon_types\":{\"catacombs\":{\"experience\":569809640},\"master_catacombs\":{\"experience\":1}},"
                + "\"player_classes\":{\"mage\":{\"experience\":100},\"tank\":{\"experience\":50}},"
                + "\"selected_dungeon_class\":\"mage\",\"secrets\":4321},"
                + "\"pets_data\":{\"pets\":[{\"type\":\"ENDER_DRAGON\",\"exp\":1000.5,\"tier\":\"LEGENDARY\",\"active\":true,"
                + "\"heldItem\":\"PET_ITEM_X\",\"candyUsed\":2},{\"exp\":1}]},"
                + "\"inventory\":{\"inv_armor\":{\"type\":0,\"data\":\"" + blob("BOOTS", "Boots", "1", "LEGS", "Legs", "1", "CHEST", "§5Chest", "1", "HELM", "§6Fancy Helmet", "1") + "\"},"
                + "\"equipment_contents\":{\"type\":0,\"data\":\"" + blob("BELT", "Belt", "1") + "\"},"
                + "\"bag_contents\":{\"talisman_bag\":{\"type\":0,\"data\":\"" + blob("TALI_A", "§aTalisman A", "1", "TALI_B", "Talisman B", "1", "TALI_C", "C", "2") + "\"}}}"
                + "}}}]}";
    }

    static String skillsJson() {
        return "{\"success\":true,\"skills\":{\"FARMING\":{\"name\":\"Farming\",\"maxLevel\":3,\"levels\":["
                + "{\"level\":1,\"totalExpRequired\":50},{\"level\":2,\"totalExpRequired\":175},{\"level\":3,\"totalExpRequired\":375}]},"
                + "\"MINING\":{\"name\":\"Mining\",\"maxLevel\":2,\"levels\":[{\"level\":1,\"totalExpRequired\":50},{\"level\":2,\"totalExpRequired\":175}]}}}";
    }

    // ---- NBT and parser ----

    @Test public void parsesTheSelectedProfileFields() throws Exception {
        Profiles ps = ProfileParser.parse(profilesJson(), UUID);
        assertEquals(2, ps.profiles().size());
        Profile p = ps.selectedOrFirst();
        assertEquals("Banana", p.name());
        assertEquals("normal", p.gameMode());
        assertEquals(2_500_000, p.bank(), 0);
        assertTrue(p.bankKnown());
        Member m = p.member();
        assertEquals(12345.5, m.purse(), 0);
        assertEquals(99, m.soloBank(), 0);
        assertTrue(m.cookieActive());
        assertEquals(23456, m.skyblockXp());
        assertEquals(234, m.skyblockLevel());
        assertEquals(1_500_000_000_000L, m.firstJoinMillis());
        assertEquals(187, m.fairySouls());
        assertEquals(60, m.skillXp().get("FARMING"), 0);
        assertEquals(0, m.skillXp().get("COMBAT"), 0);
        assertEquals(120L, (long) m.essence().get("WITHER"));
        assertEquals(250L, m.slayers().get("zombie").xp());
        assertEquals(10, (int) m.slayers().get("zombie").killsByTier().get(1));
        assertEquals(3, (int) m.slayers().get("zombie").killsByTier().get(2));
        assertEquals(569809640, m.dungeons().catacombsXp(), 0);
        assertEquals("mage", m.dungeons().selectedClass());
        assertEquals(4321, m.dungeons().secrets());
        assertEquals(1, m.pets().size());
        assertTrue(m.pets().get(0).active());
        assertEquals("ENDER_DRAGON", m.pets().get(0).type());
        assertEquals(4, m.gear().armor().size());
        assertEquals("Fancy Helmet", m.gear().armor().get(3).name());
        assertEquals("CHEST", m.gear().armor().get(2).id());
        assertEquals(3, m.gear().accessories().size());
        assertEquals(2, m.gear().accessories().get(2).count());
        assertEquals("Belt", m.gear().equipment().get(0).name());
    }

    @Test public void emptyMemberDataFallsBackToDefaults() throws Exception {
        Member m = ProfileParser.parse(profilesJson(), UUID).profiles().get(0).member();
        assertEquals(0, m.purse(), 0);
        assertEquals(-1, m.firstJoinMillis());
        assertFalse(m.hasCurrencies());
        assertFalse(m.hasSkills());
        assertNull(m.gear());
        assertTrue(m.pets().isEmpty());
    }

    @Test public void refusedAndGarbageAnswersAreReported() {
        try {
            ProfileParser.parse("{\"success\":false,\"cause\":\"Invalid API key\"}", UUID);
            fail();
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("Invalid API key"));
        }
        try {
            ProfileParser.parse("not json", UUID);
            fail();
        } catch (IllegalArgumentException expected) {
            // ok
        }
        assertTrue(ProfileParser.parse("{\"success\":true,\"profiles\":null}", UUID).profiles().isEmpty());
    }

    @Test public void damagedInventoryBlobsDoNotBreakTheProfile() {
        String json = "{\"success\":true,\"profiles\":[{\"profile_id\":\"p\",\"cute_name\":\"A\",\"selected\":true,"
                + "\"members\":{\"" + UUID + "\":{\"inventory\":{\"inv_armor\":{\"type\":0,\"data\":\"!!!notbase64\"}}}}}]}";
        Member m = ProfileParser.parse(json, UUID).profiles().get(0).member();
        assertNull(m.gear());
    }

    @Test public void nbtRejectsGarbageAndOversizedLists() {
        try {
            Nbt.read(new byte[]{10, 0, 0, 9, 0, 1, 'i', 10, 0x7f, 0x7f, 0x7f, 0x7f});
            fail();
        } catch (IOException expected) {
            // ok
        }
        try {
            Nbt.read(new byte[]{1, 0, 0, 5});
            fail();
        } catch (IOException expected) {
            // ok
        }
    }

    // ---- level tables ----

    @Test public void skillLevelsComeFromTheResourceTable() {
        LevelTables t = LevelTables.parseSkillsResource(skillsJson());
        assertEquals(0, t.skill("FARMING", 10).level());
        assertEquals(2, t.skill("farming", 200).level());
        assertEquals(3, t.skill("FARMING", 99999).level());
        assertEquals(1.0, t.skill("FARMING", 99999).progress(), 0);
        assertNull(t.skill("TAMING", 5));
        assertEquals(0.5, t.skill("FARMING", 275).progress(), 0.001);
    }

    @Test public void unusableSkillResourcesAreRejected() {
        for (String bad : new String[]{"{}", "{\"success\":false}", "{\"success\":true,\"skills\":{}}", "[]",
                "{\"success\":true,\"skills\":{\"X\":{\"levels\":[{\"totalExpRequired\":9},{\"totalExpRequired\":1}]}}}"}) {
            try {
                LevelTables.parseSkillsResource(bad);
                fail(bad);
            } catch (IllegalArgumentException expected) {
                // ok
            }
        }
    }

    @Test public void catacombsAndSlayerTables() {
        LevelTables t = LevelTables.empty();
        assertEquals(0, t.catacombs(0).level());
        assertEquals(49, t.catacombs(569_809_639).level());
        assertEquals(50, t.catacombs(569_809_640).level());
        assertEquals(51, t.catacombs(569_809_640 + 200_000_000.0).level());
        assertEquals(1, t.slayer("zombie", 5).level());
        assertEquals(9, t.slayer("zombie", 5_000_000).level());
        assertEquals(5, t.slayer("vampire", 2400).level());
        assertNull(t.slayer("nope", 1));
        assertTrue(LevelTables.knowsSlayer("wolf"));
    }

    // ---- text sections ----

    private static String text(List<ProfileSections.Section> sections) {
        StringBuilder sb = new StringBuilder();
        for (ProfileSections.Section sec : sections) {
            sb.append('[').append(sec.title()).append("]\n");
            for (ProfileSections.Line l : sec.lines()) {
                sb.append(l.label()).append(" = ").append(l.value()).append('\n');
            }
        }
        return sb.toString();
    }

    @Test public void sectionsShowRealValuesAndAdmitMissingOnes() throws Exception {
        Profile p = ProfileParser.parse(profilesJson(), UUID).selectedOrFirst();
        LevelTables t = LevelTables.parseSkillsResource(skillsJson());
        String general = text(ProfileSections.build(ProfileSections.Tab.GENERAL, p, t));
        assertTrue(general, general.contains("Purse = 12,345.5"));
        assertTrue(general, general.contains("Bank = 2,500,000"));
        assertTrue(general, general.contains("Cookie Buff = Active"));
        assertTrue(general, general.contains("SkyBlock Level = 234"));
        assertTrue(general, general.contains("First Join = 2017-07-14"));
        assertTrue(general, general.contains("Fairy Souls = 187"));
        assertTrue(general, general.contains("Net Worth = not calculated"));
        assertTrue(general, general.contains("Skill Average = unknown"));
        assertTrue(general, general.contains("Revenant = 3"));
        assertTrue(general, general.contains("Riftstalker = 1"));
        assertTrue(general, general.contains("Tarantula = no data"));
        assertTrue(general, general.contains("Wither = 120"));
        assertTrue(general, general.contains("Crimson = 0"));
        String dung = text(ProfileSections.build(ProfileSections.Tab.DUNGEONS, p, t));
        assertTrue(dung, dung.contains("Catacombs = 50"));
        assertTrue(dung, dung.contains("Secrets found = 4,321"));
        String gear = text(ProfileSections.build(ProfileSections.Tab.EQUIPMENT, p, t));
        assertTrue(gear, gear.contains("Helmet = Fancy Helmet"));
        assertTrue(gear, gear.contains("Boots = Boots"));
        String pets = text(ProfileSections.build(ProfileSections.Tab.PETS, p, t));
        assertTrue(pets, pets.contains("* Ender Dragon = Legendary"));
        String acc = text(ProfileSections.build(ProfileSections.Tab.ACCESSORIES, p, t));
        assertTrue(acc, acc.contains("Accessories (3)"));
        assertTrue(acc, acc.contains("Talisman A"));
        Profile empty = ProfileParser.parse(profilesJson(), UUID).profiles().get(0);
        for (ProfileSections.Tab tab : ProfileSections.Tab.values()) {
            assertFalse(ProfileSections.build(tab, empty, t).isEmpty());
        }
        assertTrue(text(ProfileSections.build(ProfileSections.Tab.GENERAL, empty, t)).contains("hidden by API settings"));
    }

    // ---- key storage ----

    @Test public void keyIsStoredOutsideTheConfigAndRedacted() throws Exception {
        Path dir = tmp.newFolder("cfg").toPath();
        ApiKeyStore store = new ApiKeyStore(dir);
        assertFalse(store.present());
        assertFalse(store.set("short"));
        assertFalse(store.set("has spaces and is long enough!!"));
        assertTrue(store.set("  " + KEY + " "));
        assertEquals(KEY, store.get().orElseThrow());
        assertEquals("••••••••5555", store.masked());
        assertTrue(Files.exists(dir.resolve("hypixel-api-key.txt")));
        assertFalse(Redactor.redact("failed with " + KEY).contains(KEY));
        assertTrue(new ApiKeyStore(dir).present());
        store.clear();
        assertFalse(store.present());
        assertFalse(Files.exists(dir.resolve("hypixel-api-key.txt")));
        assertEquals("plain " + KEY, Redactor.redact("plain " + KEY));
    }

    @Test public void keyNeverEntersConfigJsonOrBackups() throws Exception {
        FakePlatform platform = new FakePlatform();
        Path dir = tmp.newFolder("cfg2").toPath();
        SkytopCore core = new SkytopCore(platform, dir);
        core.start();
        try {
            assertTrue(core.actions().pvKeySet(KEY).ok());
            assertFalse(core.actions().pvKeySet(KEY).message().contains(KEY));
            core.saveNow();
            core.actions().configReset();
            try (var files = Files.walk(dir)) {
                for (Path f : (Iterable<Path>) files.filter(Files::isRegularFile)::iterator) {
                    if (f.getFileName().toString().equals("hypixel-api-key.txt")) {
                        continue;
                    }
                    assertFalse(f.toString(), Files.readString(f, StandardCharsets.ISO_8859_1).contains(KEY));
                }
            }
            assertTrue(core.actions().pvKeyClear().ok());
            assertFalse(core.profiles().keys().present());
        } finally {
            core.shutdown();
        }
    }

    // ---- transport rules ----

    @Test public void customHeadersOnlyGoToHypixel() throws Exception {
        SecureHttp http = new SecureHttp(Set.of("api.hypixel.net", "api.mojang.com"), Duration.ofSeconds(1));
        try {
            http.fetch("https://api.mojang.com/users/profiles/minecraft/x", 100, Map.of("API-Key", KEY));
            fail();
        } catch (SecureHttp.BlockedException expected) {
            assertFalse(String.valueOf(expected.getMessage()).contains(KEY));
        }
        assertTrue(SecureHttp.DEFAULT_ALLOWED_HOSTS.contains("api.mojang.com"));
        http.check(URI.create(ProfileService.PROFILES_URL + UUID));
        http.check(URI.create(ProfileService.MOJANG_URL + "Name"));
    }

    // ---- service ----

    private static final class Net {
        final List<String> urls = new ArrayList<>();
        final List<Map<String, String>> headers = new ArrayList<>();
        IOException mojangError;
        IOException hypixelError;
        String hypixelBody;

        byte[] plain(String url, int max) throws IOException {
            urls.add(url);
            if (url.startsWith(ProfileService.MOJANG_URL)) {
                if (mojangError != null) {
                    throw mojangError;
                }
                return ("{\"id\":\"" + UUID + "\",\"name\":\"Steve\"}").getBytes(StandardCharsets.UTF_8);
            }
            if (url.equals(ProfileService.SKILLS_URL)) {
                return skillsJson().getBytes(StandardCharsets.UTF_8);
            }
            throw new IOException("HTTP 404");
        }

        byte[] authed(String url, int max, Map<String, String> h) throws IOException {
            urls.add(url);
            headers.add(h);
            if (hypixelError != null) {
                throw hypixelError;
            }
            return hypixelBody.getBytes(StandardCharsets.UTF_8);
        }
    }

    private long now = 1_000_000;

    private ProfileService service(Net net) throws Exception {
        Path dir = tmp.newFolder().toPath();
        CacheStore cache = new CacheStore(dir.resolve("cache"), () -> now);
        return new ProfileService(dir, cache, net::plain, net::authed, pool, () -> now);
    }

    private static void loadAndWait(ProfileService s, String name, boolean force) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        s.load(name, force, done::countDown);
        if (s.view().phase() == ProfileService.Phase.ERROR && !s.busy()) {
            return;
        }
        assertTrue(done.await(5, TimeUnit.SECONDS));
    }

    @Test public void loadsWithTheKeyHeaderAndCachesInMemory() throws Exception {
        Net net = new Net();
        net.hypixelBody = profilesJson();
        ProfileService s = service(net);
        s.keys().set(KEY);
        loadAndWait(s, "Steve", false);
        assertEquals(s.view().message(), ProfileService.Phase.READY, s.view().phase());
        assertEquals("Steve", s.view().name());
        assertEquals(2, s.view().profiles().profiles().size());
        assertTrue(s.view().levels().hasSkills());
        assertEquals(1, net.headers.size());
        assertEquals(KEY, net.headers.get(0).get("API-Key"));
        assertFalse(net.urls.stream().anyMatch(u -> u.contains(KEY)));
        int calls = net.urls.size();
        now += 60_000;
        loadAndWait(s, "steve", false);
        assertEquals(calls, net.urls.size());
        now += 60_000;
        loadAndWait(s, "steve", true);
        assertEquals(2, net.headers.size());
    }

    @Test public void forcedReloadsAreSpacedByTenSeconds() throws Exception {
        Net net = new Net();
        net.hypixelBody = profilesJson();
        ProfileService s = service(net);
        s.keys().set(KEY);
        loadAndWait(s, "Steve", false);
        now += 2_000;
        loadAndWait(s, "Steve", true);
        assertEquals(1, net.headers.size());
    }

    @Test public void reportsMissingKeyUnknownPlayerAndHypixelErrors() throws Exception {
        Net net = new Net();
        net.hypixelBody = profilesJson();
        ProfileService s = service(net);
        loadAndWait(s, "Steve", false);
        assertEquals("NO_KEY", s.view().message());
        s.keys().set(KEY);
        loadAndWait(s, "bad name!", false);
        assertEquals(ProfileService.Phase.ERROR, s.view().phase());
        net.mojangError = new IOException("HTTP 404");
        loadAndWait(s, "Nobody", false);
        assertTrue(s.view().message().contains("not found"));
        net.mojangError = null;
        net.hypixelError = new IOException("HTTP 403");
        loadAndWait(s, "Steve", false);
        assertTrue(s.view().message().contains("403"));
        assertFalse(s.view().message().contains(KEY));
        now += 60_000;
        net.hypixelError = new IOException("HTTP 429");
        loadAndWait(s, "Steve", true);
        assertTrue(s.view().message().contains("rate limit"));
        net.hypixelError = null;
        net.hypixelBody = "{\"success\":true,\"profiles\":[]}";
        now += 60_000;
        loadAndWait(s, "Steve", true);
        assertTrue(s.view().message().contains("no SkyBlock profile"));
    }
}
