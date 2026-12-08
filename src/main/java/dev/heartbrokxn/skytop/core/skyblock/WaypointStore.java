package dev.heartbrokxn.skytop.core.skyblock;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.heartbrokxn.skytop.core.settings.ColorSetting;
import dev.heartbrokxn.skytop.core.util.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Personal waypoints (a name and a position). They are only displayed to the player, as a HUD
 * compass line; nothing about them is sent anywhere and nothing is automated.
 */
public final class WaypointStore {

    public static final int MAX_WAYPOINTS = 64;
    private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{N}_.-]{1,24}");

    public record Waypoint(String name, int x, int y, int z, int color) {
        public double distanceTo(double px, double py, double pz) {
            double dx = x + 0.5 - px;
            double dy = y - py;
            double dz = z + 0.5 - pz;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }

    private final List<Waypoint> waypoints = new ArrayList<>();
    private Runnable changeListener = () -> { };

    public void setChangeListener(Runnable listener) {
        this.changeListener = listener == null ? () -> { } : listener;
    }

    public List<Waypoint> all() {
        return List.copyOf(waypoints);
    }

    public static boolean isValidName(String name) {
        return name != null && NAME.matcher(name).matches();
    }

    /** Adds or replaces (same name, case-insensitive). Returns an error message or {@code null}. */
    public String set(String name, int x, int y, int z, int color) {
        if (!isValidName(name)) {
            return "Names use letters, digits, '_', '.' or '-' (1-24 characters, no spaces).";
        }
        if (Math.abs(x) > 30_000_000 || Math.abs(z) > 30_000_000 || y < -2048 || y > 2048) {
            return "That position is outside the world.";
        }
        for (int i = 0; i < waypoints.size(); i++) {
            if (waypoints.get(i).name().equalsIgnoreCase(name)) {
                waypoints.set(i, new Waypoint(name, x, y, z, color | 0xFF000000));
                changeListener.run();
                return null;
            }
        }
        if (waypoints.size() >= MAX_WAYPOINTS) {
            return "Too many waypoints (maximum " + MAX_WAYPOINTS + ").";
        }
        waypoints.add(new Waypoint(name, x, y, z, color | 0xFF000000));
        changeListener.run();
        return null;
    }

    public boolean remove(String name) {
        boolean removed = waypoints.removeIf(w -> w.name().equalsIgnoreCase(name == null ? "" : name.strip()));
        if (removed) {
            changeListener.run();
        }
        return removed;
    }

    public Optional<Waypoint> find(String name) {
        if (name == null) {
            return Optional.empty();
        }
        for (Waypoint w : waypoints) {
            if (w.name().equalsIgnoreCase(name.strip())) {
                return Optional.of(w);
            }
        }
        return Optional.empty();
    }

    public void clear() {
        waypoints.clear();
        changeListener.run();
    }

    /** The waypoint closest to the given position. */
    public Optional<Waypoint> nearest(double px, double py, double pz) {
        Waypoint best = null;
        double bestDist = Double.MAX_VALUE;
        for (Waypoint w : waypoints) {
            double d = w.distanceTo(px, py, pz);
            if (d < bestDist) {
                bestDist = d;
                best = w;
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * Compass arrow pointing to the waypoint relative to where the player looks.
     * {@code yaw} follows Minecraft (0 = south/+Z, 90 = west/-X).
     */
    public static String arrow(double px, double pz, float yaw, Waypoint w) {
        double dx = w.x() + 0.5 - px;
        double dz = w.z() + 0.5 - pz;
        if (Math.abs(dx) < 1.0 && Math.abs(dz) < 1.0) {
            return "●";
        }
        double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
        double rel = normalizeDegrees(targetYaw - yaw);
        String[] arrows = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
        int idx = (int) Math.floor((rel + 22.5) / 45.0);
        return arrows[Math.floorMod(idx, 8)];
    }

    /** Wraps an angle into the range [-180, 180). */
    public static double normalizeDegrees(double deg) {
        double d = deg % 360.0;
        if (d >= 180.0) {
            d -= 360.0;
        }
        if (d < -180.0) {
            d += 360.0;
        }
        return d;
    }

    public static String formatDistance(double blocks) {
        return blocks >= 1000 ? String.format(Locale.ROOT, "%.1fk", blocks / 1000.0)
                : String.valueOf(Math.round(blocks));
    }

    public JsonArray toJson() {
        JsonArray array = new JsonArray();
        for (Waypoint w : waypoints) {
            JsonObject o = new JsonObject();
            o.addProperty("name", w.name());
            o.addProperty("x", w.x());
            o.addProperty("y", w.y());
            o.addProperty("z", w.z());
            o.addProperty("color", ColorSetting.format(w.color()));
            array.add(o);
        }
        return array;
    }

    public void fromJson(JsonElement element) {
        waypoints.clear();
        if (element == null || !element.isJsonArray()) {
            return;
        }
        for (JsonElement e : element.getAsJsonArray()) {
            try {
                JsonObject o = e.getAsJsonObject();
                Integer color = ColorSetting.parse(o.get("color").getAsString());
                String name = o.get("name").getAsString();
                int x = o.get("x").getAsInt();
                int y = o.get("y").getAsInt();
                int z = o.get("z").getAsInt();
                if (isValidName(name) && waypoints.size() < MAX_WAYPOINTS && find(name).isEmpty()
                        && Text.clamp(y, -2048, 2048) == y) {
                    waypoints.add(new Waypoint(name, x, y, z, color == null ? 0xFFFFAA00 : color));
                }
            } catch (RuntimeException ex) {
                // Skip malformed entries.
            }
        }
    }
}
