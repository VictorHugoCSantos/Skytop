package dev.heartbrokxn.skytop.platform.screen;

import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.actions.ActionResult;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

/** Diana hunt: state, chain, creature and drop statistics (session or all-time) and resets. */
final class DianaPage extends PageScreen {

    private boolean allTime;

    DianaPage(SkytopCore core, Screen parent) {
        super(core, parent, "Diana");
    }

    @Override
    protected String subtitle() {
        return "Mythological Ritual hunt";
    }

    @Override
    protected List<Row> rows(Font font) {
        List<Row> rows = new ArrayList<>();
        if (!core.diana().isEnabled()) {
            rows.add(moduleOffRow("diana", "The Diana module"));
            rows.add(text("Settings for alerts and HUD panels are under Modules > Diana.", Ui.MUTED));
            return rows;
        }
        ActionResult r = core.actions().dianaLines(allTime);
        rows.add(heading(r.message()));
        rows.addAll(textRows(font, r.details(), Ui.TEXT));
        rows.add(text("Settings for alerts and HUD panels are under Modules > Diana.", Ui.MUTED));
        return rows;
    }

    @Override
    protected void controls(Controls c) {
        c.button(() -> allTime ? "Showing: all-time" : "Showing: this session", 130, () -> allTime = !allTime)
                .newLine()
                .button("Reset session", 100, () -> confirm("Reset the Diana session?",
                        "The session counters are cleared. The all-time totals stay.", "Reset session",
                        () -> report(core.actions().dianaResetSession())))
                .button("Reset all-time", 100, () -> confirm("Reset all Diana statistics?",
                        "Session and all-time totals are cleared. This cannot be undone.", "Reset all",
                        () -> report(core.actions().dianaResetAll())));
    }
}
