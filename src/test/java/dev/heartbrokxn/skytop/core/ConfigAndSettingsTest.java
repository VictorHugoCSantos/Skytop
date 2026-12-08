package dev.heartbrokxn.skytop.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.heartbrokxn.skytop.core.config.ConfigManager;
import dev.heartbrokxn.skytop.core.settings.ChoiceSetting;
import dev.heartbrokxn.skytop.core.settings.ColorSetting;
import dev.heartbrokxn.skytop.core.settings.IntSetting;
import dev.heartbrokxn.skytop.core.settings.StringListSetting;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ConfigAndSettingsTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void intSettingClampsAndRejectsGarbage() {
        IntSetting s = new IntSetting("a", "A", "", 5, 1, 10);
        s.set(99);
        assertEquals(10, s.value());
        s.fromJson(JsonParser.parseString("\"text\""));
        assertEquals(5, s.value());
        s.fromJson(JsonParser.parseString("-40"));
        assertEquals(1, s.value());
    }

    @Test
    public void choiceSettingFallsBackToDefault() {
        ChoiceSetting c = new ChoiceSetting("c", "C", "", "x", List.of("x", "y"));
        c.fromJson(JsonParser.parseString("\"z\""));
        assertEquals("x", c.get());
        c.cycle(1);
        assertEquals("y", c.get());
        c.cycle(1);
        assertEquals("x", c.get());
    }

    @Test
    public void colorParsing() {
        assertEquals(Integer.valueOf(0xFFFFAA00), ColorSetting.parse("#FFAA00"));
        assertEquals(Integer.valueOf(0x80FFAA00), ColorSetting.parse("80FFAA00"));
        assertEquals(null, ColorSetting.parse("#GG0000"));
        assertEquals(null, ColorSetting.parse("#12345"));
    }

    @Test
    public void stringListNormalizesAndLimits() {
        StringListSetting l = new StringListSetting("l", "L", "", 2, 10, String::toUpperCase, s -> s.length() >= 2);
        assertTrue(l.add("abc"));
        assertFalse(l.add("ABC"));
        assertFalse(l.add("a"));
        assertTrue(l.add("def"));
        assertFalse(l.add("ghi"));
        assertEquals(List.of("ABC", "DEF"), l.get());
    }

    @Test
    public void saveCreatesBackupsAndPrunes() throws Exception {
        ConfigManager cm = new ConfigManager(tmp.getRoot().toPath());
        JsonObject data = new JsonObject();
        for (int i = 0; i < ConfigManager.MAX_BACKUPS + 4; i++) {
            data.addProperty("n", i);
            cm.save(data);
            Thread.sleep(3);
        }
        assertEquals(ConfigManager.MAX_BACKUPS, cm.listBackups().size());
        assertEquals(ConfigManager.MAX_BACKUPS + 3, cm.load().data().get("n").getAsInt());
    }

    @Test
    public void corruptFileFallsBackToBackupAndIsKept() throws Exception {
        ConfigManager cm = new ConfigManager(tmp.getRoot().toPath());
        JsonObject data = new JsonObject();
        data.addProperty("good", true);
        cm.save(data);
        cm.save(data);
        Files.writeString(cm.file(), "{ this is not json", StandardCharsets.UTF_8);
        ConfigManager.LoadResult r = cm.load();
        assertEquals(ConfigManager.LoadResult.Source.BACKUP, r.source());
        assertTrue(r.data().get("good").getAsBoolean());
        try (var s = Files.list(tmp.getRoot().toPath())) {
            assertTrue(s.anyMatch(p -> p.getFileName().toString().startsWith("skytop.json.corrupt-")));
        }
    }

    @Test
    public void corruptWithoutBackupUsesDefaults() throws Exception {
        ConfigManager cm = new ConfigManager(tmp.getRoot().toPath());
        Files.writeString(cm.file(), "[1,2", StandardCharsets.UTF_8);
        ConfigManager.LoadResult r = cm.load();
        assertEquals(ConfigManager.LoadResult.Source.DEFAULTS, r.source());
        assertEquals(0, r.data().size());
    }

    @Test
    public void resetKeepsBackup() throws Exception {
        ConfigManager cm = new ConfigManager(tmp.getRoot().toPath());
        JsonObject data = new JsonObject();
        data.addProperty("x", 1);
        cm.save(data);
        var backup = cm.reset();
        assertTrue(backup.isPresent());
        assertTrue(Files.exists(backup.get()));
        assertFalse(Files.exists(cm.file()));
    }

    @Test
    public void readBackupRejectsPathTricks() {
        ConfigManager cm = new ConfigManager(tmp.getRoot().toPath());
        assertFalse(cm.readBackup("../skytop.json").isPresent());
        assertFalse(cm.readBackup("a/b.json").isPresent());
    }

    @Test
    public void savedFileNeverContainsCredentialLikeKeys() throws Exception {
        FakePlatform p = new FakePlatform();
        Path dir = tmp.getRoot().toPath();
        SkytopCore core = new SkytopCore(p, dir);
        core.start();
        core.saveNow();
        String text = Files.readString(dir.resolve("skytop.json")).toLowerCase();
        assertNotNull(text);
        for (String bad : new String[] {"token", "password", "session", "bearer", "secret"}) {
            assertFalse("config must not contain '" + bad + "'", text.contains(bad));
        }
        core.shutdown();
    }
}
