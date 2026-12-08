package dev.heartbrokxn.skytop.core.diana;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Burrows currently seen through particles. A burrow is reported only once both its marker particle and a type
 * particle have been seen, and disappears when its particles stop for {@link #EXPIRE_MS}.
 */
public final class BurrowMap {

    public static final long EXPIRE_MS = 2_000L;
    private static final int MAX_BURROWS = 64;

    /** A confirmed burrow at block coordinates. */
    public record Burrow(int x, int y, int z, BurrowType type) {
        public double distanceTo(double px, double py, double pz) {
            double dx = x + 0.5 - px;
            double dy = y + 0.5 - py;
            double dz = z + 0.5 - pz;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }

    private static final class Entry {
        boolean marker;
        BurrowType type = BurrowType.UNKNOWN;
        long lastSeen;
    }

    private final Map<Long, Entry> entries = new HashMap<>();
    /** The block under the particles; the particles are emitted at the top of the burrow's block. */
    private static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    public synchronized void accept(BurrowParticles.Kind kind, double px, double py, double pz, long now) {
        int x = (int) Math.floor(px);
        int y = (int) Math.floor(py) - 1;
        int z = (int) Math.floor(pz);
        long k = key(x, y, z);
        Entry e = entries.get(k);
        if (e == null) {
            if (entries.size() >= MAX_BURROWS) {
                prune(now);
                if (entries.size() >= MAX_BURROWS) {
                    return;
                }
            }
            e = new Entry();
            entries.put(k, e);
        }
        e.lastSeen = now;
        switch (kind) {
            case ENCHANT_MARKER -> e.marker = true;
            case START -> e.type = BurrowType.START;
            case MOB -> e.type = BurrowType.MOB;
            case TREASURE -> e.type = BurrowType.TREASURE;
        }
        positions.put(k, new int[] {x, y, z});
    }

    private final Map<Long, int[]> positions = new HashMap<>();

    private void prune(long now) {
        entries.entrySet().removeIf(en -> {
            boolean old = now - en.getValue().lastSeen > EXPIRE_MS;
            if (old) {
                positions.remove(en.getKey());
            }
            return old;
        });
    }

    /** Confirmed burrows, nearest to the given point first. */
    public synchronized List<Burrow> burrows(long now, double px, double py, double pz) {
        prune(now);
        List<Burrow> out = new ArrayList<>();
        for (Map.Entry<Long, Entry> en : entries.entrySet()) {
            Entry e = en.getValue();
            if (e.marker && e.type != BurrowType.UNKNOWN) {
                int[] p = positions.get(en.getKey());
                out.add(new Burrow(p[0], p[1], p[2], e.type));
            }
        }
        out.sort(Comparator.comparingDouble(b -> b.distanceTo(px, py, pz)));
        return out;
    }

    /** Removes the burrow closest to the point within {@code radius} (used when a dig message arrives). */
    public synchronized boolean removeNearest(double px, double py, double pz, double radius) {
        Long best = null;
        double bestD = radius;
        for (Map.Entry<Long, int[]> en : positions.entrySet()) {
            int[] p = en.getValue();
            double d = new Burrow(p[0], p[1], p[2], BurrowType.UNKNOWN).distanceTo(px, py, pz);
            if (d <= bestD) {
                bestD = d;
                best = en.getKey();
            }
        }
        if (best == null) {
            return false;
        }
        entries.remove(best);
        positions.remove(best);
        return true;
    }

    public synchronized void clear() {
        entries.clear();
        positions.clear();
    }
}
