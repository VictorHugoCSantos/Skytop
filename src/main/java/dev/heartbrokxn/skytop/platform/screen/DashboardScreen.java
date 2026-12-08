package dev.heartbrokxn.skytop.platform.screen;

import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.actions.Actions;
import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.module.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Overview and welcome page: what every module does with a switch next to it, grouped in collapsible sections,
 * plus the live data Skytop follows (mayor, Fire Sales, item data, Bazaar order detection status).
 * Nothing here turns a module on by itself; on a fresh install every switch is off.
 */
public final class DashboardScreen extends Screen {

    private static final int PANEL_W = 400;
    private static final int ROW_H = 16;

    private enum Kind { HEADER, TOGGLE, TEXT }

    /** One line of the page. {@code key} identifies a header or module. */
    private record Line(Kind kind, String key, String text, String detail, int color, boolean on, int height) {}

    private final SkytopCore core;
    private final Screen parent;
    private final Set<String> collapsed = new HashSet<>();
    private int scroll;

    public DashboardScreen(SkytopCore core, Screen parent) {
        super(Component.literal("Skytop dashboard"));
        this.core = core;
        this.parent = parent;
    }

    private int left() {
        return (this.width - PANEL_W) / 2;
    }

    private int top() {
        return 12;
    }

    private int panelH() {
        return Math.max(170, this.height - 54);
    }

    private int bodyTop() {
        return top() + 26;
    }

    private int bodyBottom() {
        return top() + panelH() - 6;
    }

    @Override
    protected void init() {
        super.init();
        int by = top() + panelH() + 4;
        int bw = (PANEL_W - 8) / 3;
        this.addRenderableWidget(Button.builder(Component.literal("Item browser"),
                b -> Minecraft.getInstance().setScreenAndShow(new ItemBrowserScreen(core, this))).bounds(left(), by, bw, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("All settings"),
                b -> Minecraft.getInstance().setScreenAndShow(new MenuScreen(core, this))).bounds(left() + bw + 4, by, bw, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Done"), b -> this.onClose())
                .bounds(left() + (bw + 4) * 2, by, bw, 20).build());
    }

    // ---- content ----

    private List<Line> lines(Font f) {
        List<Line> out = new ArrayList<>();
        int width = PANEL_W - 28;
        if (core.isFirstRun() || core.modules().all().stream().noneMatch(m -> !m.isAlwaysOn() && m.isEnabled())) {
            out.add(header("welcome", "Welcome to Skytop"));
            if (!collapsed.contains("welcome")) {
                for (String l : ItemBrowserScreen.wrap(f, "Every optional module starts OFF, so Skytop does nothing "
                        + "until you choose. Use the switches below to turn on only what you want. "
                        + "Modules that download data use public Hypixel pages and store them locally.", width)) {
                    out.add(new Line(Kind.TEXT, "", l, "", Ui.MUTED, false, 10));
                }
            }
        }
        Category last = null;
        List<Module> mods = new ArrayList<>();
        for (Module m : core.modules().all()) {
            if (!m.isAlwaysOn()) {
                mods.add(m);
            }
        }
        for (Module m : mods) {
            if (m.category() != last) {
                last = m.category();
                out.add(header("cat:" + last.name(), last.displayName()));
            }
            if (!collapsed.contains("cat:" + last.name())) {
                out.add(new Line(Kind.TOGGLE, m.id(), m.name(), m.description(), Ui.TEXT, m.isEnabled(), ROW_H));
            }
        }
        out.add(header("data", "Live data"));
        if (!collapsed.contains("data")) {
            section(out, f, "Mayor", core.mayor().isEnabled(), core.mayor().lines());
            section(out, f, "Fire Sales", core.fireSale().isEnabled(), core.fireSale().lines());
            String items = core.itemBrowser().isEnabled() || core.itemValidation().isEnabled()
                    ? core.items().status().message() : "Item data is not loaded (item browser and validation are off).";
            out.add(new Line(Kind.TEXT, "", "Items: " + items, "", Ui.MUTED, false, 10));
            out.add(new Line(Kind.TEXT, "", "Bazaar order detection: " + core.bazaarOrders().statusLine(), "", Ui.MUTED, false, 10));
        }
        return out;
    }

    private void section(List<Line> out, Font f, String title, boolean enabled, List<String> body) {
        if (!enabled) {
            out.add(new Line(Kind.TEXT, "", title + ": module is off.", "", Ui.MUTED, false, 10));
            return;
        }
        out.add(new Line(Kind.TEXT, "", title + ":", "", Ui.ACCENT, false, 10));
        for (String l : body) {
            for (String w : ItemBrowserScreen.wrap(f, "  " + l, PANEL_W - 28)) {
                out.add(new Line(Kind.TEXT, "", w, "", Ui.TEXT, false, 10));
            }
        }
    }

    private Line header(String key, String label) {
        return new Line(Kind.HEADER, key, label, "", Ui.ACCENT, !collapsed.contains(key), 16);
    }

    private int contentHeight(List<Line> lines) {
        int h = 0;
        for (Line l : lines) {
            h += l.height();
        }
        return h;
    }

    // ---- rendering ----

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // drawn in extractRenderState
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        Font f = this.getFont();
        g.fill(0, 0, this.width, this.height, Ui.DIM);
        Ui.panel(g, left(), top(), PANEL_W, panelH());
        g.text(f, "Skytop " + SkytopCore.VERSION, left() + 8, top() + 8, Ui.ACCENT, true);
        g.text(f, "Dashboard", left() + 8 + f.width("Skytop " + SkytopCore.VERSION) + 8, top() + 8, Ui.MUTED, false);
        List<Line> lines = lines(f);
        int max = Math.max(0, contentHeight(lines) - (bodyBottom() - bodyTop()));
        scroll = Math.max(0, Math.min(scroll, max));
        int x = left() + 10;
        int w = PANEL_W - 20;
        int y = bodyTop() - scroll;
        g.enableScissor(left() + 4, bodyTop(), left() + PANEL_W - 4, bodyBottom());
        try {
            for (Line l : lines) {
                if (y + l.height() >= bodyTop() && y <= bodyBottom()) {
                    boolean hover = Ui.inside(mx, my, x, y, w, l.height()) && my >= bodyTop() && my < bodyBottom();
                    draw(g, f, l, x, y, w, hover);
                }
                y += l.height();
            }
        } finally {
            g.disableScissor();
        }
        if (max > 0) {
            int track = bodyBottom() - bodyTop();
            int thumb = Math.max(14, track * track / (track + max));
            int ty = bodyTop() + (track - thumb) * scroll / max;
            Ui.roundRect(g, left() + PANEL_W - 7, ty, 3, thumb, 1, Ui.BORDER);
        }
        super.extractRenderState(g, mx, my, pt);
    }

    private void draw(GuiGraphicsExtractor g, Font f, Line l, int x, int y, int w, boolean hover) {
        switch (l.kind()) {
            case HEADER -> {
                Ui.roundRect(g, x, y + 1, w, 14, 4, hover ? 0xFF2C2F47 : 0xFF222438);
                g.text(f, (l.on() ? "v " : "> ") + l.text(), x + 6, y + 4, Ui.ACCENT, false);
            }
            case TOGGLE -> {
                if (hover) {
                    Ui.roundRect(g, x, y, w, ROW_H, 4, Ui.HOVER);
                }
                g.text(f, l.text(), x + 8, y + 4, Ui.TEXT, false);
                int nameW = f.width(l.text());
                int room = w - 8 - nameW - 12 - 34;
                if (room > 30) {
                    g.text(f, trim(f, l.detail(), room), x + 8 + nameW + 10, y + 4, Ui.MUTED, false);
                }
                Ui.pill(g, x + w - 30, y + 2, l.on());
            }
            case TEXT -> g.text(f, l.text(), x + 8, y + 1, l.color(), false);
        }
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
        if (my < bodyTop() || my >= bodyBottom() || mx < left() + 10 || mx >= left() + PANEL_W - 10) {
            return false;
        }
        int y = bodyTop() - scroll;
        for (Line l : lines(this.getFont())) {
            if (my >= y && my < y + l.height()) {
                if (l.kind() == Kind.HEADER) {
                    if (!collapsed.remove(l.key())) {
                        collapsed.add(l.key());
                    }
                    return true;
                }
                if (l.kind() == Kind.TOGGLE) {
                    core.actions().module(l.key(), Actions.ModuleOp.TOGGLE);
                    return true;
                }
                return false;
            }
            y += l.height();
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, scroll + (int) Math.round(-scrollY * 14));
        return true;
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
}
