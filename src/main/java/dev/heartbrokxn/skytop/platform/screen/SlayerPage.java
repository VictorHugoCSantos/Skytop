package dev.heartbrokxn.skytop.platform.screen;

import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.actions.ActionResult;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

/** Slayer quest statistics and progress, with a confirmed reset. */
final class SlayerPage extends PageScreen {

    SlayerPage(SkytopCore core, Screen parent) {
        super(core, parent, "Slayer");
    }

    @Override
    protected String subtitle() {
        return "quest statistics and progress";
    }

    @Override
    protected List<Row> rows(Font font) {
        List<Row> rows = new ArrayList<>();
        if (!core.slayer().isEnabled()) {
            rows.add(moduleOffRow("slayer", "The Slayer module"));
            rows.add(text("It only reads Slayer messages from chat while it is on.", Ui.MUTED));
        }
        ActionResult r = core.actions().slayerLines();
        rows.add(heading(r.message()));
        rows.addAll(textRows(font, r.details(), Ui.TEXT));
        return rows;
    }

    @Override
    protected void controls(Controls c) {
        c.button("Reset statistics", 110, () -> confirm("Reset the Slayer statistics?",
                "Bosses killed, failed quests and the average quest time of this session are cleared.",
                "Reset", () -> report(core.actions().slayerReset())));
    }
}
