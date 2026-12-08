package dev.heartbrokxn.skytop.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import dev.heartbrokxn.skytop.core.security.Integrity;
import dev.heartbrokxn.skytop.core.settings.BooleanSetting;
import dev.heartbrokxn.skytop.core.settings.ChoiceSetting;
import dev.heartbrokxn.skytop.core.settings.IntSetting;
import dev.heartbrokxn.skytop.core.settings.SettingParser;
import dev.heartbrokxn.skytop.core.settings.StringListSetting;
import dev.heartbrokxn.skytop.core.update.ReleaseInfo;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.List;
import java.util.Map;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class IntegrityAndUpdateTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void sha256KnownVector() throws Exception {
        // Well-known SHA-256 of "abc".
        String expected = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        assertEquals(expected, Integrity.sha256Hex("abc".getBytes(StandardCharsets.UTF_8)));
        Path f = tmp.newFile("a.bin").toPath();
        Files.write(f, "abc".getBytes(StandardCharsets.UTF_8));
        assertEquals(expected, Integrity.sha256Hex(f));
        assertTrue(Integrity.digestsMatch(expected.toUpperCase(), expected));
        assertFalse(Integrity.digestsMatch(expected, expected.replace('b', 'c')));
        assertFalse(Integrity.digestsMatch(null, expected));
    }

    @Test
    public void sumsFileParsingRejectsOddLines() {
        String h = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        Map<String, String> m = Integrity.parseSha256Sums(h + "  skytop-1.0-beta.jar\n" + h + " *other.jar\n"
                + "nothex  x.jar\n" + h + "  ../evil.jar\n" + h + "x\n");
        assertEquals(2, m.size());
        assertEquals(h, m.get("skytop-1.0-beta.jar"));
        assertEquals(h, m.get("other.jar"));
    }

    @Test
    public void ed25519SignatureAcceptsGoodRejectsTampered() throws Exception {
        KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        byte[] message = "release 1.0-beta sha256=abc".getBytes(StandardCharsets.UTF_8);
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(pair.getPrivate());
        signer.update(message);
        byte[] sig = signer.sign();
        assertTrue(Integrity.verifyEd25519(message, sig, pair.getPublic()));
        byte[] tampered = message.clone();
        tampered[0] ^= 1;
        assertFalse(Integrity.verifyEd25519(tampered, sig, pair.getPublic()));
        KeyPair other = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        assertFalse(Integrity.verifyEd25519(message, sig, other.getPublic()));
        assertFalse(Integrity.verifyEd25519(message, new byte[3], pair.getPublic()));
        assertFalse(Integrity.verifyEd25519(message, sig, null));
    }

    @Test
    public void versionComparison() {
        assertTrue(ReleaseInfo.isNewer("v1.1", "1.0-beta"));
        assertTrue(ReleaseInfo.isNewer("1.0", "1.0-beta"));
        assertFalse(ReleaseInfo.isNewer("1.0-beta", "1.0"));
        assertFalse(ReleaseInfo.isNewer("1.0-beta", "1.0-beta"));
        assertTrue(ReleaseInfo.isNewer("1.0-beta.2", "1.0-beta.1"));
        assertTrue(ReleaseInfo.isNewer("1.0.1", "1.0"));
        assertFalse(ReleaseInfo.isNewer("garbage", "1.0"));
        assertFalse(ReleaseInfo.isNewer("2.0", null));
    }

    @Test
    public void releaseJsonParsing() {
        String json = "{\"tag_name\":\"v1.1\",\"html_url\":\"https://github.com/VictorHugoCSantos/Skytop/releases/tag/v1.1\","
                + "\"prerelease\":false,\"assets\":[{\"name\":\"SHA256SUMS.txt\",\"browser_download_url\":\"https://github.com/x/y\"}]}";
        ReleaseInfo r = ReleaseInfo.parse(json).orElseThrow();
        assertEquals("v1.1", r.tag());
        assertEquals("https://github.com/x/y", r.sha256SumsUrl());
        // a release page outside github.com is refused, as is junk
        assertFalse(ReleaseInfo.parse(json.replace("https://github.com/VictorHugoCSantos", "https://evil.example/VictorHugoCSantos")).isPresent());
        assertFalse(ReleaseInfo.parse("{}").isPresent());
        assertFalse(ReleaseInfo.parse("nope").isPresent());
    }

    @Test
    public void settingParser() {
        BooleanSetting b = new BooleanSetting("b", "B", "", false);
        assertEquals(null, SettingParser.apply(b, "on"));
        assertTrue(b.on());
        assertEquals("Use true, false or toggle.", SettingParser.apply(b, "maybe"));
        IntSetting i = new IntSetting("i", "I", "", 5, 1, 10, 1, "s");
        assertEquals(null, SettingParser.apply(i, "7"));
        assertEquals(7, i.value());
        assertEquals("Use a number between 1 and 10.", SettingParser.apply(i, "11"));
        assertEquals("Use a whole number between 1 and 10.", SettingParser.apply(i, "x"));
        ChoiceSetting c = new ChoiceSetting("c", "C", "", "A", List.of("A", "B"));
        assertEquals(null, SettingParser.apply(c, "b"));
        assertEquals("B", c.get());
        StringListSetting l = new StringListSetting("l", "L", "", 3, 10, null, null);
        assertTrue(SettingParser.apply(l, "x").startsWith("This is a list"));
        assertEquals("7s", SettingParser.display(i));
    }
}
