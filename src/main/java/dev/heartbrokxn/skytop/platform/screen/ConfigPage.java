package dev.heartbrokxn.skytop.platform.screen;

import dev.heartbrokxn.skytop.core.SkytopCore;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

/** Configuration file: reload, reset to defaults, and restore one of the automatic backups. */
final class ConfigPage extends PageScreen {

    ConfigPage(SkytopCore core, Screen parent) {
        super(core, parent, "Config and backups");
    }

    @Override
    protected String subtitle() {
        return "config/skytop/skytop.json";
    }

    @Override
    protected List<Row> rows(Font font) {
        List<Row> rows = new ArrayList<>();
        rows.add(heading("Backups (newest first)"));
        List<String> names = cached("backups", core.actions()::backupNames);
        if (names.isEmpty()) {
            rows.add(text("No backups yet. One is made automatically each time the file is saved.", Ui.MUTED));
        }
        for (String name : names) {
            rows.add(item(name, Link.of("restore", () -> confirm("Restore this backup?",
                    "Settings, layouts and shortcuts are replaced by the ones in " + name + ". The current "
                            + "settings are saved as a backup first.", "Restore",
                    () -> report(core.actions().configRestore(name))))));
        }
        if (!core.lastLoadNote().isEmpty()) {
            rows.add(heading("Last load"));
            rows.addAll(textRows(font, List.of(core.lastLoadNote()), Ui.MUTED));
        }
        return rows;
    }

    @Override
    protected void controls(Controls c) {
        c.button("Reload from disk", 110, () -> report(core.actions().configReload()))
                .button("Reset to defaults", 110, () -> confirm("Reset everything to defaults?",
                        "All settings, layouts and shortcuts go back to their defaults and every optional module is "
                                + "switched off. A backup of the current file is kept.", "Reset everything",
                        () -> report(core.actions().configReset())));
    }
}
