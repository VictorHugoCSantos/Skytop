package dev.heartbrokxn.skytop.core.profile;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Minimal NBT reader for the base64 + gzip inventory blobs of the Hypixel API.
 * Compounds become {@code Map<String,Object>}, lists become {@code List<Object>}, numbers their boxed type.
 * Size and depth are limited so a damaged or hostile blob cannot exhaust memory.
 */
public final class Nbt {

    public static final int MAX_UNCOMPRESSED = 4 * 1024 * 1024;
    private static final int MAX_DEPTH = 32;

    private Nbt() {}

    public static Map<String, Object> fromBase64Gzip(String base64) throws IOException {
        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(base64.trim());
        } catch (IllegalArgumentException e) {
            throw new IOException("Not valid base64");
        }
        try (InputStream gz = new GZIPInputStream(new ByteArrayInputStream(raw))) {
            return read(gz.readNBytes(MAX_UNCOMPRESSED + 1));
        }
    }

    public static Map<String, Object> read(byte[] data) throws IOException {
        if (data.length > MAX_UNCOMPRESSED) {
            throw new IOException("NBT data too large");
        }
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        int type = in.readUnsignedByte();
        if (type != 10) {
            throw new IOException("NBT root is not a compound");
        }
        in.readUTF();
        Object root = readPayload(in, 10, 0);
        @SuppressWarnings("unchecked")
        Map<String, Object> map = (Map<String, Object>) root;
        return map;
    }

    private static Object readPayload(DataInputStream in, int type, int depth) throws IOException {
        if (depth > MAX_DEPTH) {
            throw new IOException("NBT nested too deeply");
        }
        switch (type) {
            case 1: return in.readByte();
            case 2: return in.readShort();
            case 3: return in.readInt();
            case 4: return in.readLong();
            case 5: return in.readFloat();
            case 6: return in.readDouble();
            case 7: {
                int n = checkLength(in.readInt(), in);
                byte[] b = new byte[n];
                in.readFully(b);
                return b;
            }
            case 8: return in.readUTF();
            case 9: {
                int elem = in.readUnsignedByte();
                int n = in.readInt();
                if (n < 0 || n > in.available()) {
                    if (n != 0) {
                        throw new IOException("Bad NBT list length");
                    }
                }
                List<Object> list = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    list.add(readPayload(in, elem, depth + 1));
                }
                return list;
            }
            case 10: {
                Map<String, Object> map = new LinkedHashMap<>();
                while (true) {
                    int t = in.readUnsignedByte();
                    if (t == 0) {
                        return map;
                    }
                    String name = in.readUTF();
                    map.put(name, readPayload(in, t, depth + 1));
                }
            }
            case 11: {
                int n = checkLength(in.readInt(), in);
                int[] a = new int[n];
                for (int i = 0; i < n; i++) {
                    a[i] = in.readInt();
                }
                return a;
            }
            case 12: {
                int n = checkLength(in.readInt(), in);
                long[] a = new long[n];
                for (int i = 0; i < n; i++) {
                    a[i] = in.readLong();
                }
                return a;
            }
            default:
                throw new IOException("Unknown NBT tag " + type);
        }
    }

    private static int checkLength(int n, DataInputStream in) throws IOException {
        if (n < 0 || n > in.available()) {
            throw new IOException("Bad NBT array length");
        }
        return n;
    }

    /** Child compound, or an empty map. */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> compound(Map<String, Object> parent, String key) {
        Object o = parent.get(key);
        return o instanceof Map ? (Map<String, Object>) o : Map.of();
    }

    /** Child list of compounds (non-compounds skipped). */
    @SuppressWarnings("unchecked")
    public static List<Map<String, Object>> compounds(Map<String, Object> parent, String key) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (parent.get(key) instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map) {
                    out.add((Map<String, Object>) o);
                }
            }
        }
        return out;
    }
}
