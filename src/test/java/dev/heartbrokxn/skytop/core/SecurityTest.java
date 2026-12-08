package dev.heartbrokxn.skytop.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import dev.heartbrokxn.skytop.core.log.Redactor;
import dev.heartbrokxn.skytop.core.net.SecureHttp;

import java.net.URI;
import org.junit.Test;

public class SecurityTest {

    @Test
    public void redactsBearerAndJwt() {
        String jwt = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkw.SflKxwRJSMeKKF2QT4fwpMeJf36POk6yJV";
        String out = Redactor.redact("Authorization: Bearer abcdef1234567890 and " + jwt);
        assertFalse(out.contains("abcdef1234567890"));
        assertFalse(out.contains("eyJhbGci"));
        assertTrue(out.contains(Redactor.MASK));
    }

    @Test
    public void redactsKeyValueAndUrlParams() {
        String out = Redactor.redact("accessToken=supersecretvalue&x=1 https://a.b/c?key=ABCDEF123456&ok=1");
        assertFalse(out.contains("supersecretvalue"));
        assertFalse(out.contains("ABCDEF123456"));
        assertTrue(out.contains("ok=1"));
    }

    @Test
    public void leavesNormalTextAlone() {
        String text = "Bazaar updated: 12 items";
        assertEquals(text, Redactor.redact(text));
        assertFalse(Redactor.containsSecret(text));
    }

    @Test
    public void httpIsRefused() throws Exception {
        SecureHttp http = new SecureHttp();
        try {
            http.check(URI.create("http://api.hypixel.net/v2/skyblock/bazaar"));
            fail("plain http must be refused");
        } catch (SecureHttp.BlockedException expected) {
            // ok
        }
    }

    @Test
    public void unknownHostIsRefused() {
        SecureHttp http = new SecureHttp();
        for (String url : new String[] {"https://evil.example.com/x", "https://api.hypixel.net.evil.com/",
                "https://user:pw@api.hypixel.net/", "https://api.hypixel.net:8443/"}) {
            try {
                http.check(URI.create(url));
                fail("must be refused: " + url);
            } catch (SecureHttp.BlockedException expected) {
                // ok
            }
        }
    }

    @Test
    public void allowedHostPasses() throws Exception {
        new SecureHttp().check(URI.create("https://api.hypixel.net/v2/skyblock/bazaar"));
    }
}
