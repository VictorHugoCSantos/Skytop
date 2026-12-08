package dev.heartbrokxn.skytop.platform.screen;

import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.actions.ActionResult;
import dev.heartbrokxn.skytop.core.platform.PlatformApi;
import dev.heartbrokxn.skytop.core.skyblock.WaypointStore;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Personal waypoints: add by coordinates or at your position, list with distance, remove, clear. */
final class WaypointsPage extends PageScreen {

    WaypointsPage(SkytopCore core, Screen parent) {
        super(core, parent, "Waypoints");
    }

    @Override
    protected String subtitle() {
        return "saved places and how far they are";
    }

    @Override
    protected List<Row> rows(Font font) {
        List<Row> rows = new ArrayList<>();
        if (!core.waypoints().isEnabled()) {
            rows.add(moduleOffRow("waypoints", "The Waypoints module"));
        }
        Optional<PlatformApi.PlayerPos> pos = core.platform().playerPosition();
        rows.add(heading("Saved waypoints"));
        List<WaypointStore.Waypoint> all = core.waypoints().store().all();
        if (all.isEmpty()) {
            rows.add(text("None yet. Fill in a name below and press Add.", Ui.MUTED));
        }
        for (WaypointStore.Waypoint w : all) {
            String distance = pos.map(p -> "  " + WaypointStore.formatDistance(w.distanceTo(p.x(), p.y(), p.z())) + " away")
                    .orElse("");
            rows.add(item(w.name() + "  " + w.x() + ", " + w.y() + ", " + w.z() + distance,
                    Link.danger("remove", () -> report(core.actions().waypointRemove(w.name())))));
        }
        return rows;
    }

    @Override
    protected void controls(Controls c) {
        c.field("name", 110, 24)
                .field("x", 52, 8)
                .field("y", 52, 8)
                .field("z", 52, 8)
                .newLine()
                .button("Add", 50, this::add)
                .button("Use my position", 100, this::fillPosition)
                .button("Clear all", 70, () -> confirm("Remove all waypoints?",
                        "Every saved waypoint is deleted. This cannot be undone.", "Remove all",
                        () -> report(core.actions().waypointClear())));
    }

    /** With x, y and z filled in the waypoint goes there; with all three empty it goes where you stand. */
    private void add() {
        String x = value(1);
        String y = value(2);
        String z = value(3);
        ActionResult r;
        if (x.isEmpty() && y.isEmpty() && z.isEmpty()) {
            r = core.actions().waypointSetHere(value(0));
        } else {
            try {
                r = core.actions().waypointSet(value(0), Integer.parseInt(x), Integer.parseInt(y), Integer.parseInt(z));
            } catch (NumberFormatException e) {
                r = ActionResult.fail("Coordinates must be whole numbers, and all three are needed (or leave all empty).");
            }
        }
        report(r);
        if (r.ok()) {
            for (int i = 0; i < 4; i++) {
                setValue(i, "");
            }
        }
    }

    private void fillPosition() {
        Optional<PlatformApi.PlayerPos> pos = core.platform().playerPosition();
        if (pos.isEmpty()) {
            report(ActionResult.fail("You are not in a world."));
            return;
        }
        setValue(1, Integer.toString((int) Math.floor(pos.get().x())));
        setValue(2, Integer.toString((int) Math.floor(pos.get().y())));
        setValue(3, Integer.toString((int) Math.floor(pos.get().z())));
        report(ActionResult.ok("Coordinates filled in from your position. Give it a name and press Add."));
    }

    @Override
    protected void onSubmit(int index) {
        add();
    }
}
