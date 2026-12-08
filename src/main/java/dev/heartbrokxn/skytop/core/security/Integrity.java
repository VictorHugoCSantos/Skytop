package dev.heartbrokxn.skytop.core.security;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Integrity helpers built only on the JDK's standard algorithms (SHA-256, Ed25519). Skytop does not
 * implement any cryptography of its own.
 */
public final class Integrity {

    private Integrity() {}

    public static String sha256Hex(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) != -1) {
                digest.update(buf, 0, n);
            }
            return hex(digest.digest());
        } catch (GeneralSecurityException e) {
            throw new IOException("SHA-256 is not available", e);
        }
    }

    public static String sha256Hex(byte[] data) {
        try {
            return hex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    public static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }

    /** Compares two hex digests without early exit, ignoring case. */
    public static boolean digestsMatch(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        byte[] x = a.strip().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        byte[] y = b.strip().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(x, y);
    }

    /**
     * Parses a {@code sha256sum}-style file: {@code <64 hex chars> <space>[*]<file name>} per line.
     * Lines that do not match are ignored.
     */
    public static Map<String, String> parseSha256Sums(String text) {
        Map<String, String> map = new HashMap<>();
        if (text == null) {
            return map;
        }
        for (String line : text.split("\\R")) {
            String l = line.strip();
            if (l.length() < 66) {
                continue;
            }
            String hash = l.substring(0, 64);
            String rest = l.substring(64);
            if (!hash.matches("[0-9a-fA-F]{64}") || rest.isEmpty() || !Character.isWhitespace(rest.charAt(0))) {
                continue;
            }
            String name = rest.strip();
            if (name.startsWith("*")) {
                name = name.substring(1);
            }
            if (!name.isEmpty() && !name.contains("/") && !name.contains("\\")) {
                map.put(name, hash.toLowerCase(Locale.ROOT));
            }
        }
        return map;
    }

    /** Verifies an Ed25519 signature. Returns false (never throws) for any invalid input. */
    public static boolean verifyEd25519(byte[] message, byte[] signature, PublicKey key) {
        if (message == null || signature == null || key == null) {
            return false;
        }
        try {
            Signature sig = Signature.getInstance("Ed25519");
            sig.initVerify(key);
            sig.update(message);
            return sig.verify(signature);
        } catch (GeneralSecurityException | RuntimeException e) {
            return false;
        }
    }
}
