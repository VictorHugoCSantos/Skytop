package dev.heartbrokxn.skytop.platform.screen;

import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.module.Module;
import dev.heartbrokxn.skytop.core.settings.BooleanSetting;
import dev.heartbrokxn.skytop.core.settings.ChoiceSetting;
import dev.heartbrokxn.skytop.core.settings.ColorSetting;
import dev.heartbrokxn.skytop.core.settings.IntSetting;
import dev.heartbrokxn.skytop.core.settings.Setting;
import dev.heartbrokxn.skytop.core.settings.StringListSetting;
import dev.heartbrokxn.skytop.core.settings.StringSetting;
import dev.heartbrokxn.skytop.platform.SkytopClient;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The main Skytop menu: every module and every setting, editable in game. */
public final class MenuScreen extends Screen {

    private static final int PANEL_W = 400;
    private static final int ROW_H = 16;
    private static final int LIST_W = 112;

    /** One visible line of the right-hand panel. */
    private record Row(Setting<?> setting, boolean moduleSwitch, String listEntry, int y) {}

    private final SkytopCore core;
    private Module selected;
    private int moduleScroll;
    private int rowScroll;
    private Setting<?> editing;
    private String status = "";
    private int statusColor = Ui.MUTED;
    private String expandedListKey = "";
    private EditBox editBox;
    private Button applyButton;
    private Button resetModuleButton;

    public MenuScreen(SkytopCore core) {
        super(Component.literal("Skytop"));
        this.core = core;
        List<Module> all = core.modules().all();
        for (Module m : all) {
            if (!m.settings().isEmpty() || !m.isAlwaysOn()) {
                selected = m;
                break;
            }
        }
    }

    // ---- geometry ----

    private int left() {
        return (this.width - PANEL_W) / 2;
    }

    private int top() {
        return 16;
    }

    private int panelH() {
        return Math.max(160, this.height - 70);
    }

    private int rightX() {
        return left() + LIST_W + 12;
    }

    private int rightW() {
        return PANEL_W - LIST_W - 18;
    }

    private int rowsTop() {
        return top() + 28;
    }

    private int rowsBottom() {
        return top() + panelH() - 56;
    }

    @Override
    protected void init() {
        super.init();
        Font f = this.getFont();
        int by = top() + panelH() + 6;
        int bx = left();
        int bw = (PANEL_W - 16) / 5;
        this.addRenderableWidget(Button.builder(Component.literal("Dashboard"),
                b -> Minecraft.getInstance().setScreen(new DashboardScreen(core, this))).bounds(bx, by, bw, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("HUD editor"),
                b -> Minecraft.getInstance().setScreen(new HudEditorScreen(core, this))).bounds(bx + bw + 4, by, bw, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Shortcuts"),
                b -> Minecraft.getInstance().setScreen(new ShortcutScreen(core, this))).bounds(bx + (bw + 4) * 2, by, bw, 20).build());
        resetModuleButton = Button.builder(Component.literal("Reset module"), b -> resetSelected())
                .bounds(bx + (bw + 4) * 3, by, bw, 20).build();
        this.addRenderableWidget(resetModuleButton);
        this.addRenderableWidget(Button.builder(Component.literal("Done"), b -> this.onClose())
                .bounds(bx + (bw + 4) * 4, by, bw, 20).build());

        int ey = top() + panelH() - 48;
        editBox = new EditBox(f, rightX(), ey, rightW() - 54, 18, Component.literal("Value"));
        editBox.setMaxLength(200);
        editBox.visible = false;
        this.addRenderableWidget(editBox);
        applyButton = Button.builder(Component.literal("Apply"), b -> applyEdit())
                .bounds(rightX() + rightW() - 50, ey - 1, 50, 20).build();
        applyButton.visible = false;
        this.addRenderableWidget(applyButton);
        syncEditor();
    }

    // ---- rows ----

    private List<Row> buildRows() {
        List<Row> rows = new ArrayList<>();
        if (selected == null) {
            return rows;
        }
        int y = 0;
        if (!selected.isAlwaysOn()) {
            rows.add(new Row(null, true, null, y));
            y += ROW_H;
        }
        for (Setting<?> s : selected.settings()) {
            rows.add(new Row(s, false, null, y));
            y += ROW_H;
            if (s instanceof StringListSetting list && list.key().equals(expandedListKey)) {
                for (String entry : list.get()) {
                    rows.add(new Row(s, false, entry, y));
                    y += ROW_H;
                }
            }
        }
        return rows;
    }

    private int contentHeight() {
        List<Row> rows = buildRows();
        return rows.isEmpty() ? 0 : rows.get(rows.size() - 1).y() + ROW_H;
    }

    /** How many pixels the module list is taller than its visible area. */
    private int moduleListOverflow() {
        int total = 0;
        Category last = null;
        for (Module m : core.modules().all()) {
            if (m.isAlwaysOn() && m.settings().isEmpty()) {
                continue;
            }
            if (m.category() != last) {
                last = m.category();
                total += 13;
            }
            total += ROW_H;
        }
        return Math.max(0, total - (panelH() - 30));
    }

    private int maxRowScroll() {
        return Math.max(0, contentHeight() - (rowsBottom() - rowsTop()));
    }

    // ---- rendering ----

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // Drawn in extractRenderState so that the order of panels and widgets is under our control.
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        Font f = this.getFont();
        g.fill(0, 0, this.width, this.height, Ui.DIM);
        Ui.panel(g, left(), top(), PANEL_W, panelH());
        g.text(f, "Skytop " + SkytopCore.VERSION, left() + 8, top() + 8, Ui.ACCENT, true);
        g.text(f, "by Heartbrokxn", left() + 8 + f.width("Skytop " + SkytopCore.VERSION) + 8, top() + 8, Ui.MUTED, false);
        drawModuleList(g, f, mouseX, mouseY);
        g.fill(left() + LIST_W + 6, top() + 22, left() + LIST_W + 7, top() + panelH() - 6, Ui.BORDER);
        drawSettings(g, f, mouseX, mouseY);
        if (!status.isEmpty()) {
            g.text(f, status, rightX(), top() + panelH() - 18, statusColor, false);
        }
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void drawModuleList(GuiGraphicsExtractor g, Font f, int mx, int my) {
        int y = top() + 24 - moduleScroll;
        int x = left() + 6;
        int clipTop = top() + 22;
        int clipBottom = top() + panelH() - 6;
        g.enableScissor(x, clipTop, x + LIST_W, clipBottom);
        try {
            Category last = null;
            for (Module m : core.modules().all()) {
                if (m.isAlwaysOn() && m.settings().isEmpty()) {
                    continue;
                }
                if (m.category() != last) {
                    last = m.category();
                    g.text(f, last.displayName().toUpperCase(Locale.ROOT), x + 2, y + 3, Ui.MUTED, false);
                    y += 13;
                }
                boolean hover = Ui.inside(mx, my, x, y, LIST_W, ROW_H) && my >= clipTop && my < clipBottom;
                if (m == selected) {
                    Ui.roundRect(g, x, y, LIST_W, ROW_H, 4, Ui.SELECTED);
                } else if (hover) {
                    Ui.roundRect(g, x, y, LIST_W, ROW_H, 4, Ui.HOVER);
                }
                int dot = m.isEnabled() ? Ui.GOOD : Ui.BAD;
                Ui.roundRect(g, x + 3, y + 5, 6, 6, 3, dot);
                g.text(f, m.name(), x + 14, y + 4, Ui.TEXT, false);
                y += ROW_H;
            }
        } finally {
            g.disableScissor();
        }
    }

    private void drawSettings(GuiGraphicsExtractor g, Font f, int mx, int my) {
        if (selected == null) {
            return;
        }
        int x = rightX();
        g.text(f, selected.name(), x, top() + 8, Ui.TEXT, true);
        String desc = selected.description();
        g.text(f, desc, x, top() + 19, Ui.MUTED, false);
        int clipTop = rowsTop();
        int clipBottom = rowsBottom();
        g.enableScissor(x, clipTop, x + rightW(), clipBottom);
        try {
            for (Row r : buildRows()) {
                int y = clipTop + r.y() - rowScroll;
                if (y + ROW_H < clipTop || y > clipBottom) {
                    continue;
                }
                boolean hover = Ui.inside(mx, my, x, y, rightW(), ROW_H) && my >= clipTop && my < clipBottom;
                if (hover) {
                    Ui.roundRect(g, x, y, rightW(), ROW_H, 4, Ui.HOVER);
                }
                drawRow(g, f, r, x, y);
            }
        } finally {
            g.disableScissor();
        }
        // Description of the hovered setting.
        for (Row r : buildRows()) {
            int y = clipTop + r.y() - rowScroll;
            if (r.setting() != null && Ui.inside(mx, my, x, y, rightW(), ROW_H) && my >= clipTop && my < clipBottom) {
                g.text(f, trim(f, r.setting().description(), rightW()), x, top() + panelH() - 30, Ui.MUTED, false);
                break;
            }
        }
    }

    private void drawRow(GuiGraphicsExtractor g, Font f, Row r, int x, int y) {
        int w = rightW();
        if (r.moduleSwitch()) {
            g.text(f, "Enabled", x + 4, y + 4, Ui.TEXT, false);
            drawSwitch(g, f, selected.isEnabled(), x + w - 30, y + 3);
            return;
        }
        Setting<?> s = r.setting();
        if (r.listEntry() != null) {
            g.text(f, "  • " + r.listEntry(), x + 4, y + 4, Ui.TEXT, false);
            g.text(f, "remove", x + w - f.width("remove") - 4, y + 4, Ui.BAD, false);
            return;
        }
        g.text(f, s.label(), x + 4, y + 4, Ui.TEXT, false);
        if (s instanceof BooleanSetting b) {
            drawSwitch(g, f, b.on(), x + w - 30, y + 3);
        } else if (s instanceof IntSetting i) {
            String value = i.value() + i.unit();
            int vw = f.width(value);
            int right = x + w - 4;
            g.text(f, "+", right - 6, y + 4, Ui.ACCENT, false);
            g.text(f, value, right - 14 - vw, y + 4, Ui.TEXT, false);
            g.text(f, "-", right - 14 - vw - 12, y + 4, Ui.ACCENT, false);
        } else if (s instanceof ChoiceSetting c) {
            String value = "< " + c.get() + " >";
            g.text(f, value, x + w - f.width(value) - 4, y + 4, Ui.ACCENT, false);
        } else if (s instanceof ColorSetting c) {
            g.fill(x + w - 16, y + 3, x + w - 4, y + 13, c.get() | 0xFF000000);
            g.text(f, ColorSetting.format(c.get()), x + w - 20 - f.width("#FFFFFFFF"), y + 4, Ui.MUTED, false);
        } else if (s instanceof StringSetting str) {
            String value = trim(f, str.get().isEmpty() ? "(empty)" : str.get(), w / 2);
            g.text(f, value, x + w - f.width(value) - 4, y + 4, Ui.ACCENT, false);
        } else if (s instanceof StringListSetting list) {
            String value = list.get().size() + " item" + (list.get().size() == 1 ? "" : "s")
                    + (list.key().equals(expandedListKey) ? " ▲" : " ▼");
            g.text(f, value, x + w - f.width(value) - 4, y + 4, Ui.ACCENT, false);
        }
    }

    private void drawSwitch(GuiGraphicsExtractor g, Font f, boolean on, int x, int y) {
        Ui.pill(g, x, y - 1, on);
    }

    private static String trim(Font f, String s, int maxWidth) {
        if (f.width(s) <= maxWidth) {
            return s;
        }
        String t = s;
        while (t.length() > 1 && f.width(t + "...") > maxWidth) {
            t = t.substring(0, t.length() - 1);
        }
        return t + "...";
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        double mx = event.x();
        double my = event.y();
        int button = event.button();
        if (clickModuleList(mx, my)) {
            return true;
        }
        int x = rightX();
        for (Row r : buildRows()) {
            int y = rowsTop() + r.y() - rowScroll;
            if (my < rowsTop() || my >= rowsBottom() || !Ui.inside(mx, my, x, y, rightW(), ROW_H)) {
                continue;
            }
            clickRow(r, mx, button, event.hasShiftDown());
            return true;
        }
        return false;
    }

    private boolean clickModuleList(double mx, double my) {
        int x = left() + 6;
        if (mx < x || mx >= x + LIST_W || my < top() + 22 || my >= top() + panelH() - 6) {
            return false;
        }
        int y = top() + 24 - moduleScroll;
        Category last = null;
        for (Module m : core.modules().all()) {
            if (m.isAlwaysOn() && m.settings().isEmpty()) {
                continue;
            }
            if (m.category() != last) {
                last = m.category();
                y += 13;
            }
            if (my >= y && my < y + ROW_H) {
                selected = m;
                rowScroll = 0;
                editing = null;
                expandedListKey = "";
                status = "";
                syncEditor();
                return true;
            }
            y += ROW_H;
        }
        return true;
    }

    private void clickRow(Row r, double mx, int button, boolean shift) {
        status = "";
        if (r.moduleSwitch()) {
            core.modules().setEnabled(selected.id(), !selected.isEnabled());
            return;
        }
        Setting<?> s = r.setting();
        if (r.listEntry() != null) {
            ((StringListSetting) s).remove(r.listEntry());
            return;
        }
        int w = rightW();
        int right = rightX() + w - 4;
        if (s instanceof BooleanSetting b) {
            b.toggle();
        } else if (s instanceof IntSetting i) {
            int step = i.step() * (shift ? 5 : 1);
            // The rightmost 14 pixels are the "+" button; the rest of the row is "-". A right click always adds.
            boolean plus = mx >= right - 14 || button == 1;
            i.set(i.value() + (plus ? step : -step));
        } else if (s instanceof ChoiceSetting c) {
            c.cycle(button == 1 ? -1 : 1);
        } else if (s instanceof ColorSetting || s instanceof StringSetting) {
            editing = s;
            syncEditor();
        } else if (s instanceof StringListSetting list) {
            if (list.key().equals(expandedListKey)) {
                expandedListKey = "";
                editing = null;
            } else {
                expandedListKey = list.key();
                editing = list;
            }
            syncEditor();
        }
    }

    private void syncEditor() {
        if (editBox == null) {
            return;
        }
        boolean show = editing != null;
        editBox.visible = show;
        applyButton.visible = show;
        if (!show) {
            editBox.setFocused(false);
            return;
        }
        if (editing instanceof ColorSetting c) {
            editBox.setValue(ColorSetting.format(c.get()));
        } else if (editing instanceof StringSetting s) {
            editBox.setValue(s.get());
        } else {
            editBox.setValue("");
        }
        editBox.setFocused(true);
    }

    private void applyEdit() {
        if (editing == null) {
            return;
        }
        String text = editBox.getValue();
        if (editing instanceof ColorSetting c) {
            Integer parsed = ColorSetting.parse(text);
            if (parsed == null) {
                fail("Use a color like #FFAA00.");
            } else {
                c.set(parsed);
                ok("Saved.");
            }
        } else if (editing instanceof StringSetting s) {
            if (!s.accepts(text)) {
                fail("That value is not accepted.");
            } else {
                s.set(text);
                ok("Saved.");
            }
        } else if (editing instanceof StringListSetting l) {
            if (l.add(text)) {
                editBox.setValue("");
                ok("Added.");
            } else {
                fail("Not added: invalid, duplicate, or the list is full.");
            }
        }
    }

    private void ok(String message) {
        status = message;
        statusColor = Ui.GOOD;
    }

    private void fail(String message) {
        status = message;
        statusColor = Ui.BAD;
    }

    private void resetSelected() {
        if (selected == null) {
            return;
        }
        for (Setting<?> s : selected.settings()) {
            s.reset();
        }
        ok(selected.name() + " settings reset to defaults.");
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (editBox != null && editBox.visible && editBox.isFocused()) {
            if (event.isConfirmation()) {
                applyEdit();
                return true;
            }
            if (event.isEscape()) {
                editing = null;
                syncEditor();
                return true;
            }
            if (editBox.keyPressed(event)) {
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (editBox != null && editBox.visible && editBox.isFocused() && editBox.charTyped(event)) {
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int delta = (int) Math.round(-scrollY * 14);
        if (mouseX < rightX() - 6) {
            moduleScroll = Math.max(0, Math.min(moduleScroll + delta, moduleListOverflow()));
        } else {
            rowScroll = Math.max(0, Math.min(rowScroll + delta, maxRowScroll()));
        }
        return true;
    }

    @Override
    public void onClose() {
        core.saveNow();
        Minecraft.getInstance().setScreen(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
