package dev.heartbrokxn.skytop.platform.screen;

import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.actions.ActionResult;
import dev.heartbrokxn.skytop.core.hud.HudElementSpec;
import dev.heartbrokxn.skytop.core.hud.HudElementState;
import dev.heartbrokxn.skytop.core.hud.HudGeometry;
import dev.heartbrokxn.skytop.core.hud.LayoutManager;
import dev.heartbrokxn.skytop.platform.hud.HudRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Drag HUD elements where you want them. Everything is stored per layout, relative to a screen anchor,
 * so a layout keeps working when the window size or GUI scale changes.
 */
public final class HudEditorScreen extends Screen {

    private static final int PANEL_W = 150;
    private static final int ROW_H = 16;
    private static final int SNAP = 4;
    private static final int[] PALETTE = {0xFFFFFFFF, 0xFFFFAA00, 0xFF55FF55, 0xFF55FFFF, 0xFFFF5555, 0xFFAAAAAA, 0xFFFF55FF};

    private final SkytopCore core;
    private final Screen parent;
    private final Map<String, HudRenderer.Box> boxes = new LinkedHashMap<>();
    private String selectedId = "";
    private String draggingId = "";
    private int grabDx;
    private int grabDy;
    private String message = "";
    private int messageColor = Ui.BAD;
    private EditBox newLayoutName;

    public HudEditorScreen(SkytopCore core, Screen parent) {
        super(Component.literal("Skytop HUD editor"));
        this.core = core;
        this.parent = parent;
        List<HudElementSpec> specs = core.layouts().specs();
        if (!specs.isEmpty()) {
            selectedId = specs.get(0).id();
        }
    }

    @Override
    protected void init() {
        super.init();
        Font f = this.getFont();
        int y = this.height - 24;
        int x = 6;
        x = addButton("<", x, y, 20, b -> cycleLayout(-1));
        x = addButton(">", x, y, 20, b -> cycleLayout(1));
        x = addButton("Delete", x, y, 46, b -> {
            String name = core.layouts().activeName();
            Minecraft.getInstance().setScreenAndShow(new ConfirmScreen(this, "Delete layout '" + name + "'?",
                    "The layout and the positions saved in it are removed.", "Delete",
                    () -> report(core.actions().hudDelete(name))));
        });
        x = addButton("Reset layout", x, y, 72, b -> Minecraft.getInstance().setScreenAndShow(new ConfirmScreen(this,
                "Reset the active layout?", "Every element goes back to its default position, size and visibility.",
                "Reset", () -> report(core.actions().hudResetLayout()))));
        newLayoutName = new EditBox(f, x + 4, y, 84, 20, Component.literal("Layout name"));
        newLayoutName.setMaxLength(24);
        newLayoutName.setHint(Component.literal("new layout"));
        this.addRenderableWidget(newLayoutName);
        x += 4 + 84 + 2;
        addButton("Create", x, y, 44, b -> createLayout());
        addButton("Done", this.width - 56, y, 50, b -> this.onClose());
    }

    private int addButton(String label, int x, int y, int w, Button.OnPress action) {
        this.addRenderableWidget(Button.builder(Component.literal(label), action).bounds(x, y, w, 20).build());
        return x + w + 2;
    }

    private void cycleLayout(int direction) {
        List<String> names = core.layouts().layoutNames();
        int idx = names.indexOf(core.layouts().activeName());
        String next = names.get(Math.floorMod(idx + direction, names.size()));
        report(core.actions().hudSwitch(next));
    }

    private void createLayout() {
        ActionResult result = core.actions().hudCreate(newLayoutName.getValue().strip());
        report(result);
        if (result.ok()) {
            newLayoutName.setValue("");
        }
    }

    private void report(ActionResult result) {
        message = result.message();
        messageColor = result.ok() ? Ui.GOOD : Ui.BAD;
    }

    // ---- rendering ----

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // Drawn in extractRenderState; see MenuScreen for the reason.
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        Font f = this.getFont();
        g.fill(0, 0, this.width, this.height, 0x70000000);
        drawGrid(g);
        boxes.clear();
        for (HudElementSpec spec : core.layouts().specs()) {
            HudElementState state = core.layouts().state(spec.id());
            if (!state.isEnabled() || !spec.isActive()) {
                continue;
            }
            List<String> lines = spec.lines();
            if (lines.isEmpty()) {
                lines = spec.sampleLines();
            }
            HudRenderer.Box box = HudRenderer.draw(g, f, spec, state, lines, this.width, this.height);
            boxes.put(spec.id(), box);
            boolean selected = spec.id().equals(selectedId);
            boolean hover = box.contains(mouseX, mouseY);
            if (selected || hover) {
                Ui.border(g, box.x() - 1, box.y() - 1, box.width() + 2, box.height() + 2,
                        selected ? Ui.ACCENT : 0x88FFFFFF);
            }
        }
        g.text(f, "HUD editor  •  layout: " + core.layouts().activeName(), 6, 6, Ui.ACCENT, true);
        g.text(f, "Drag elements. Scroll = scale. Arrows = nudge (Shift = 5px). R = reset element.", 6, 18,
                Ui.MUTED, false);
        if (!message.isEmpty()) {
            g.text(f, message, 6, 30, messageColor, false);
        }
        drawSidePanel(g, f, mouseX, mouseY);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void drawGrid(GuiGraphicsExtractor g) {
        g.fill(this.width / 2, 0, this.width / 2 + 1, this.height, 0x20FFFFFF);
        g.fill(0, this.height / 2, this.width, this.height / 2 + 1, 0x20FFFFFF);
    }

    private int panelX() {
        return this.width - PANEL_W - 6;
    }

    private void drawSidePanel(GuiGraphicsExtractor g, Font f, int mx, int my) {
        int x = panelX();
        int y = 6;
        int h = this.height - 40;
        Ui.panel(g, x, y, PANEL_W, h);
        int ry = y + 6;
        g.text(f, "Elements", x + 6, ry, Ui.ACCENT, false);
        ry += 14;
        for (HudElementSpec spec : core.layouts().specs()) {
            HudElementState st = core.layouts().state(spec.id());
            boolean sel = spec.id().equals(selectedId);
            boolean hover = Ui.inside(mx, my, x + 2, ry, PANEL_W - 4, ROW_H);
            if (sel) {
                g.fill(x + 2, ry, x + PANEL_W - 2, ry + ROW_H, Ui.SELECTED);
            } else if (hover) {
                g.fill(x + 2, ry, x + PANEL_W - 2, ry + ROW_H, Ui.HOVER);
            }
            int color = !spec.isActive() ? Ui.MUTED : (st.isEnabled() ? Ui.GOOD : Ui.BAD);
            g.fill(x + 6, ry + 5, x + 12, ry + 11, color);
            g.text(f, spec.displayName() + (spec.isActive() ? "" : " (module off)"), x + 17, ry + 4,
                    spec.isActive() ? Ui.TEXT : Ui.MUTED, false);
            ry += ROW_H;
        }
        ry += 6;
        HudElementSpec spec = core.layouts().spec(selectedId).orElse(null);
        if (spec == null) {
            return;
        }
        HudElementState st = core.layouts().state(selectedId);
        g.fill(x + 6, ry, x + PANEL_W - 6, ry + 1, Ui.BORDER);
        ry += 6;
        ry = valueRow(g, f, x, ry, "Visible", st.isEnabled() ? "yes" : "no");
        ry = valueRow(g, f, x, ry, "Scale", st.scalePercent() + "%");
        ry = valueRow(g, f, x, ry, "Opacity", st.opacity() + "%");
        ry = valueRow(g, f, x, ry, "Background", st.backgroundOpacity() + "%");
        ry = valueRow(g, f, x, ry, "Shadow", st.shadow() ? "on" : "off");
        g.text(f, "Text color", x + 6, ry + 4, Ui.TEXT, false);
        g.fill(x + PANEL_W - 22, ry + 3, x + PANEL_W - 8, ry + 13, st.textColor());
        ry += ROW_H;
        g.text(f, "Anchor", x + 6, ry + 4, Ui.TEXT, false);
        String anchor = st.anchor().name().toLowerCase().replace('_', ' ');
        g.text(f, anchor, x + PANEL_W - 8 - f.width(anchor), ry + 4, Ui.MUTED, false);
    }

    private int valueRow(GuiGraphicsExtractor g, Font f, int x, int y, String label, String value) {
        g.text(f, label, x + 6, y + 4, Ui.TEXT, false);
        String shown = "< " + value + " >";
        g.text(f, shown, x + PANEL_W - 8 - f.width(shown), y + 4, Ui.ACCENT, false);
        return y + ROW_H;
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        double mx = event.x();
        double my = event.y();
        if (mx >= panelX()) {
            return clickPanel(mx, my, event.button(), event.hasShiftDown());
        }
        String hit = "";
        for (Map.Entry<String, HudRenderer.Box> e : boxes.entrySet()) {
            if (e.getValue().contains(mx, my)) {
                hit = e.getKey();
            }
        }
        if (hit.isEmpty()) {
            return false;
        }
        selectedId = hit;
        if (event.button() == 0) {
            draggingId = hit;
            grabDx = (int) mx - boxes.get(hit).x();
            grabDy = (int) my - boxes.get(hit).y();
        }
        return true;
    }

    private boolean clickPanel(double mx, double my, int button, boolean shiftDown) {
        int x = panelX();
        int ry = 6 + 6 + 14;
        for (HudElementSpec spec : core.layouts().specs()) {
            if (Ui.inside(mx, my, x + 2, ry, PANEL_W - 4, ROW_H)) {
                if (spec.id().equals(selectedId) || mx < x + 14) {
                    HudElementState st = core.layouts().state(spec.id());
                    st.setEnabled(!st.isEnabled());
                    core.layouts().changed();
                }
                selectedId = spec.id();
                return true;
            }
            ry += ROW_H;
        }
        ry += 12; // same spacing as in drawSidePanel (gap, separator line, gap)
        if (core.layouts().spec(selectedId).isEmpty()) {
            return true;
        }
        HudElementState st = core.layouts().state(selectedId);
        int dir = button == 1 ? -1 : 1;
        int shift = shiftDown ? 5 : 1;
        if (Ui.inside(mx, my, x, ry, PANEL_W, ROW_H)) {
            st.setEnabled(!st.isEnabled());
        } else if (Ui.inside(mx, my, x, ry + ROW_H, PANEL_W, ROW_H)) {
            st.setScalePercent(st.scalePercent() + dir * 10 * shift);
        } else if (Ui.inside(mx, my, x, ry + ROW_H * 2, PANEL_W, ROW_H)) {
            st.setOpacity(st.opacity() + dir * 10 * shift);
        } else if (Ui.inside(mx, my, x, ry + ROW_H * 3, PANEL_W, ROW_H)) {
            st.setBackgroundOpacity(st.backgroundOpacity() + dir * 10 * shift);
        } else if (Ui.inside(mx, my, x, ry + ROW_H * 4, PANEL_W, ROW_H)) {
            st.setShadow(!st.shadow());
        } else if (Ui.inside(mx, my, x, ry + ROW_H * 5, PANEL_W, ROW_H)) {
            int idx = 0;
            for (int i = 0; i < PALETTE.length; i++) {
                if ((PALETTE[i] | 0xFF000000) == st.textColor()) {
                    idx = i;
                }
            }
            st.setTextColor(PALETTE[Math.floorMod(idx + dir, PALETTE.length)]);
        } else {
            return true;
        }
        core.layouts().changed();
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (draggingId.isEmpty()) {
            return super.mouseDragged(event, dragX, dragY);
        }
        moveTo(draggingId, (int) event.x() - grabDx, (int) event.y() - grabDy, true);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (!draggingId.isEmpty()) {
            draggingId = "";
            core.layouts().changed();
            return true;
        }
        return super.mouseReleased(event);
    }

    /** Moves an element to an absolute position, optionally snapping to the screen edges and center lines. */
    private void moveTo(String id, int x, int y, boolean snap) {
        HudRenderer.Box box = boxes.get(id);
        HudElementState st = core.layouts().state(id);
        if (box == null) {
            return;
        }
        int nx = x;
        int ny = y;
        if (snap) {
            nx = snapAxis(nx, box.width(), this.width);
            ny = snapAxis(ny, box.height(), this.height);
        }
        HudGeometry.place(st, nx, ny, this.width, this.height, box.width(), box.height());
    }

    private static int snapAxis(int pos, int size, int total) {
        if (Math.abs(pos) <= SNAP) {
            return 0;
        }
        if (Math.abs(pos + size - total) <= SNAP) {
            return total - size;
        }
        if (Math.abs(pos + size / 2 - total / 2) <= SNAP) {
            return total / 2 - size / 2;
        }
        return pos;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        String target = "";
        for (Map.Entry<String, HudRenderer.Box> e : boxes.entrySet()) {
            if (e.getValue().contains(mouseX, mouseY)) {
                target = e.getKey();
            }
        }
        if (target.isEmpty()) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        HudElementState st = core.layouts().state(target);
        st.setScalePercent(st.scalePercent() + (scrollY > 0 ? 5 : -5));
        selectedId = target;
        core.layouts().changed();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (newLayoutName != null && newLayoutName.isFocused()) {
            if (event.isConfirmation()) {
                createLayout();
                return true;
            }
            if (!event.isEscape() && newLayoutName.keyPressed(event)) {
                return true;
            }
        }
        HudRenderer.Box box = boxes.get(selectedId);
        if (box != null && (newLayoutName == null || !newLayoutName.isFocused())) {
            int step = event.hasShiftDown() ? 5 : 1;
            if (event.isLeft()) {
                moveTo(selectedId, box.x() - step, box.y(), false);
                core.layouts().changed();
                return true;
            }
            if (event.isRight()) {
                moveTo(selectedId, box.x() + step, box.y(), false);
                core.layouts().changed();
                return true;
            }
            if (event.isUp()) {
                moveTo(selectedId, box.x(), box.y() - step, false);
                core.layouts().changed();
                return true;
            }
            if (event.isDown()) {
                moveTo(selectedId, box.x(), box.y() + step, false);
                core.layouts().changed();
                return true;
            }
            if (event.key() == 82) { // GLFW_KEY_R
                core.layouts().resetElement(selectedId);
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (newLayoutName != null && newLayoutName.isFocused() && newLayoutName.charTyped(event)) {
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public void onClose() {
        core.saveNow();
        Minecraft.getInstance().setScreenAndShow(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Exposed for tests of the layout name rule. */
    static boolean validLayoutName(String name) {
        return LayoutManager.isValidName(name);
    }
}
