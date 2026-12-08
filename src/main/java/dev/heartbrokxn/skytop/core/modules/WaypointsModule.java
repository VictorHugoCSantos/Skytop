package dev.heartbrokxn.skytop.core.modules;

import dev.heartbrokxn.skytop.core.hud.HudAnchor;
import dev.heartbrokxn.skytop.core.hud.HudElementSpec;
import dev.heartbrokxn.skytop.core.hud.HudElementState;
import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.module.Module;
import dev.heartbrokxn.skytop.core.platform.PlatformApi;
import dev.heartbrokxn.skytop.core.settings.BooleanSetting;
import dev.heartbrokxn.skytop.core.settings.IntSetting;
import dev.heartbrokxn.skytop.core.skyblock.WaypointStore;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Personal waypoints shown as a HUD list with a compass arrow and distance. Purely informational:
 * no in-world rendering tricks, no pathing, no movement of any kind.
 */
public final class WaypointsModule extends Module {

    private final WaypointStore store = new WaypointStore();

    public final IntSetting maxShown = setting(new IntSetting("maxShown", "Waypoints shown",
            "How many of the closest waypoints are listed.", 3, 1, 8));
    public final BooleanSetting showDistance = setting(new BooleanSetting("showDistance", "Show distance",
            "Show the distance in blocks next to each waypoint.", true));

    public WaypointsModule() {
        super("waypoints", "Waypoints", "Personal waypoints with a compass arrow.", Category.SKYBLOCK, false);
        store.setChangeListener(this::requestSave);
    }

    public WaypointStore store() {
        return store;
    }

    @Override
    public com.google.gson.JsonElement dataToJson() {
        return store.toJson();
    }

    @Override
    public void dataFromJson(com.google.gson.JsonElement element) {
        store.fromJson(element);
    }

    @Override
    public List<HudElementSpec> hudElements() {
        return List.of(new HudElementSpec("waypoints", "Waypoints",
                HudElementState.at(HudAnchor.BOTTOM_LEFT, 4, -4), this::hudLines,
                List.of("Waypoints", "↑ Spawn  120m", "↗ Mine  340m"), this::isEnabled));
    }

    private List<String> hudLines() {
        List<WaypointStore.Waypoint> all = store.all();
        if (all.isEmpty()) {
            return List.of();
        }
        Optional<PlatformApi.PlayerPos> pos = ctx().platform().playerPosition();
        if (pos.isEmpty()) {
            return List.of();
        }
        PlatformApi.PlayerPos p = pos.get();
        List<WaypointStore.Waypoint> sorted = new ArrayList<>(all);
        sorted.sort(Comparator.comparingDouble(w -> w.distanceTo(p.x(), p.y(), p.z())));
        List<String> lines = new ArrayList<>();
        lines.add("§6Waypoints");
        for (int i = 0; i < Math.min(maxShown.value(), sorted.size()); i++) {
            WaypointStore.Waypoint w = sorted.get(i);
            String line = WaypointStore.arrow(p.x(), p.z(), p.yaw(), w) + " " + w.name();
            if (showDistance.on()) {
                line += " §7" + WaypointStore.formatDistance(w.distanceTo(p.x(), p.y(), p.z())) + "m";
            }
            lines.add(line);
        }
        return lines;
    }
}
