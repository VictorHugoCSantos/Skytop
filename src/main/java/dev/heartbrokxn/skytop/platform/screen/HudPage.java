package dev.heartbrokxn.skytop.platform.screen;

import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.hud.HudElementSpec;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

/** HUD layouts and elements: switch, create, rename, delete, reset, show or hide, and open the drag editor. */
final class HudPage extends PageScreen {

    HudPage(SkytopCore core, Screen parent) {
        super(core, parent, "HUD");
    }

    @Override
    protected String subtitle() {
        return "layouts and elements; drag them in the editor";
    }

    @Override
    protected List<Row> rows(Font font) {
        List<Row> rows = new ArrayList<>();
        String active = core.layouts().activeName();
        rows.add(heading("Layouts"));
        for (String name : core.layouts().layoutNames()) {
            boolean isActive = name.equals(active);
            List<Link> links = new ArrayList<>();
            if (!isActive) {
                links.add(Link.of("use", () -> report(core.actions().hudSwitch(name))));
            }
            links.add(Link.danger("delete", () -> confirm("Delete layout '" + name + "'?",
                    "The layout and the positions saved in it are removed. HUD elements fall back to the "
                            + "layout that becomes active.", "Delete", () -> report(core.actions().hudDelete(name)))));
            rows.add(item((isActive ? "● " : "○ ") + name + (isActive ? "  (active)" : ""), links.toArray(new Link[0])));
        }
        rows.add(heading("Elements in layout '" + active + "'"));
        for (HudElementSpec spec : core.layouts().specs()) {
            boolean visible = core.layouts().state(spec.id()).isEnabled();
            String note = spec.isActive() ? "" : "  (its module is off)";
            rows.add(item(spec.displayName() + "  " + (visible ? "visible" : "hidden") + note,
                    Link.of(visible ? "hide" : "show", () -> report(core.actions().hudToggleElement(spec.id()))),
                    Link.of("reset", () -> report(core.actions().hudResetElement(spec.id())))));
        }
        rows.add(text("Elements only appear while their module is on. Drag them in the HUD editor.", Ui.MUTED));
        return rows;
    }

    @Override
    protected void controls(Controls c) {
        c.field("layout name", 150, 24)
                .button("Create", 60, this::create)
                .button("Rename active", 90, this::rename)
                .newLine()
                .button("Open HUD editor", 110, () -> open(new HudEditorScreen(core, this)))
                .button("Reset layout", 90, () -> confirm("Reset the active layout?",
                        "Every element of the layout '" + core.layouts().activeName() + "' goes back to its default "
                                + "position, size and visibility.", "Reset",
                        () -> report(core.actions().hudResetLayout())));
    }

    private void create() {
        reportAndClear(core.actions().hudCreate(value(0)), 0);
    }

    private void rename() {
        reportAndClear(core.actions().hudRename(core.layouts().activeName(), value(0)), 0);
    }

    @Override
    protected void onSubmit(int index) {
        create();
    }
}
