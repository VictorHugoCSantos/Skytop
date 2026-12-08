package dev.heartbrokxn.skytop.core.modules;

import dev.heartbrokxn.skytop.core.event.Events;
import dev.heartbrokxn.skytop.core.hud.HudAnchor;
import dev.heartbrokxn.skytop.core.hud.HudElementSpec;
import dev.heartbrokxn.skytop.core.hud.HudElementState;
import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.module.Module;
import dev.heartbrokxn.skytop.core.platform.PlatformApi;
import dev.heartbrokxn.skytop.core.settings.BooleanSetting;
import dev.heartbrokxn.skytop.core.util.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Small info panel: session time, coordinates and facing direction. */
public final class InfoModule extends Module {

    public final BooleanSetting showCoords = setting(new BooleanSetting("showCoords", "Coordinates",
            "Show your block position.", true));
    public final BooleanSetting showDirection = setting(new BooleanSetting("showDirection", "Direction",
            "Show the compass direction you face.", true));
    public final BooleanSetting showUptime = setting(new BooleanSetting("showUptime", "Session time",
            "Show how long you have been connected.", true));

    private volatile long connectedAt;

    public InfoModule() {
        super("info", "Info panel", "Coordinates, direction and session time.", Category.HUD, false);
    }

    @Override
    protected void onEnable() {
        if (connectedAt == 0 && ctx().platform().serverHost().isPresent()) {
            connectedAt = ctx().platform().nowMillis();
        }
        listen(Events.ConnectionEvent.class, e -> connectedAt = e.connected() ? ctx().platform().nowMillis() : 0);
    }

    @Override
    public List<HudElementSpec> hudElements() {
        return List.of(new HudElementSpec("info", "Info panel",
                HudElementState.at(HudAnchor.TOP_LEFT, 4, 4), this::hudLines,
                List.of("XYZ: 120 72 -340", "Facing: North-East", "Session: 1:12:05"), this::isEnabled));
    }

    /** Eight-way compass name for a Minecraft yaw (0 = south). */
    public static String compass(float yaw) {
        String[] names = {"South", "South-West", "West", "North-West", "North", "North-East", "East", "South-East"};
        int idx = (int) Math.floor((Text.clamp(((yaw % 360) + 360) % 360, 0, 359.999) + 22.5) / 45.0) % 8;
        return names[idx];
    }

    private List<String> hudLines() {
        List<String> lines = new ArrayList<>();
        Optional<PlatformApi.PlayerPos> pos = ctx().platform().playerPosition();
        if (pos.isPresent()) {
            PlatformApi.PlayerPos p = pos.get();
            if (showCoords.on()) {
                lines.add(String.format(Locale.ROOT, "XYZ: %d %d %d", (int) Math.floor(p.x()),
                        (int) Math.floor(p.y()), (int) Math.floor(p.z())));
            }
            if (showDirection.on()) {
                lines.add("Facing: " + compass(p.yaw()));
            }
        }
        if (showUptime.on() && connectedAt > 0) {
            lines.add("Session: " + Text.duration(ctx().platform().nowMillis() - connectedAt));
        }
        return lines;
    }
}
