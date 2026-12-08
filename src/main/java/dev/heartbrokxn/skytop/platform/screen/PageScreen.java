package dev.heartbrokxn.skytop.platform.screen;

import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.actions.ActionResult;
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
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Base of the Skytop pages (HUD, Bazaar, Slayer, ...). A page is a scrollable list of rows that is rebuilt from the
 * live state of the mod on every frame (so a change made anywhere, including by a chat command, shows up at once),
 * a few input fields and buttons at the bottom, and one status line for success, error and loading feedback.
 * Pages contain no logic of their own: every button calls a method of {@code core.actions()}, the same one
 * the matching chat command calls.
 */
abstract class PageScreen extends Screen {

    static final int PANEL_W = 400;
    private static final int ROW_H = 14;
    private static final int CONTROL_LINE_H = 22;
    private static final long CACHE_MS = 1000;

    /** A clickable word at the right end of a row. */
    record Link(String label, int color, Runnable action) {
        static Link of(String label, Runnable action) {
            return new Link(label, Ui.ACCENT, action);
        }

        static Link danger(String label, Runnable action) {
            return new Link(label, Ui.BAD, action);
        }
    }

    enum Kind { HEADING, TEXT, ITEM }

    /** One line of the list. */
    record Row(Kind kind, String text, int color, List<Link> links) {
        int height() {
            return kind == Kind.HEADING ? 18 : ROW_H;
        }
    }

    static Row heading(String text) {
        return new Row(Kind.HEADING, text, Ui.ACCENT, List.of());
    }

    static Row text(String text, int color) {
        return new Row(Kind.TEXT, text, color, List.of());
    }

    static Row item(String text, Link... links) {
        return new Row(Kind.ITEM, text, Ui.TEXT, List.of(links));
    }

    /** Collects the input fields and buttons of a page; they are laid out line by line above the Back button. */
    protected static final class Controls {
        private record Spec(boolean field, int line, int width, String label, Supplier<String> dynamicLabel, int maxLength,
                            Runnable action, BooleanSupplier enabled) {}

        private final List<Spec> specs = new ArrayList<>();
        private int line;

        /** Next fields and buttons go on a new line. */
        Controls newLine() {
            line++;
            return this;
        }

        Controls field(String hint, int width, int maxLength) {
            specs.add(new Spec(true, line, width, hint, null, maxLength, null, () -> true));
            return this;
        }

        Controls button(String label, int width, Runnable action) {
            return button(label, width, action, () -> true);
        }

        Controls button(String label, int width, Runnable action, BooleanSupplier enabled) {
            specs.add(new Spec(false, line, width, label, null, 0, action, enabled));
            return this;
        }

        /** A button whose text is recomputed every frame (for toggles). */
        Controls button(Supplier<String> label, int width, Runnable action) {
            specs.add(new Spec(false, line, width, label.get(), label, 0, action, () -> true));
            return this;
        }

        private int lines() {
            return specs.isEmpty() ? 0 : line + 1;
        }
    }

    private record Placed(Button button, Supplier<String> label, BooleanSupplier enabled) {}

    protected final SkytopCore core;
    protected final Screen parent;
    private final String pageTitle;
    private final List<EditBox> fields = new ArrayList<>();
    private final List<Placed> buttons = new ArrayList<>();
    private final Map<String, Object> cache = new HashMap<>();
    private final Map<String, Long> cacheTime = new HashMap<>();
    private int scroll;
    private volatile String status = "";
    private volatile int statusColor = Ui.MUTED;
    private volatile boolean loading;

    protected PageScreen(SkytopCore core, Screen parent, String title) {
        super(Component.literal(title));
        this.core = core;
        this.parent = parent;
        this.pageTitle = title;
    }

    // ---- what a page provides ----

    protected abstract String subtitle();

    /** The rows, built from live state. Called every frame, so keep it cheap (use {@link #cached}). */
    protected abstract List<Row> rows(Font font);

    protected void controls(Controls c) {}

    /** Called when Enter is pressed in input field {@code index}. */
    protected void onSubmit(int index) {}

    // ---- helpers for pages ----

    protected final String value(int index) {
        return index < fields.size() ? fields.get(index).getValue().strip() : "";
    }

    protected final void setValue(int index, String text) {
        fields.get(index).setValue(text);
    }

    /** Shows the outcome of an operation in the status line. Safe to call from the worker thread. */
    protected final void report(ActionResult result) {
        loading = false;
        status = result.message();
        statusColor = result.ok() ? Ui.GOOD : Ui.BAD;
        synchronized (cache) {
            cache.clear();
            cacheTime.clear();
        }
    }

    /** Reports the result and clears an input field when the operation worked. */
    protected final void reportAndClear(ActionResult result, int fieldIndex) {
        report(result);
        if (result.ok()) {
            setValue(fieldIndex, "");
        }
    }

    /** Shows a loading message until {@link #report} is called. */
    protected final void loading(String message) {
        loading = true;
        status = message;
        statusColor = Ui.ACCENT;
    }

    protected final void confirm(String question, String detail, String yesLabel, Runnable onYes) {
        Minecraft.getInstance().setScreenAndShow(new ConfirmScreen(this, question, detail, yesLabel, onYes));
    }

    protected final void open(Screen next) {
        Minecraft.getInstance().setScreenAndShow(next);
    }

    /** Memoizes something expensive (disk listing, report building) for a second. */
    @SuppressWarnings("unchecked")
    protected final <T> T cached(String key, Supplier<T> compute) {
        long now = System.currentTimeMillis();
        synchronized (cache) {
            Long at = cacheTime.get(key);
            if (at == null || now - at > CACHE_MS || !cache.containsKey(key)) {
                cache.put(key, compute.get());
                cacheTime.put(key, now);
            }
            return (T) cache.get(key);
        }
    }

    protected final List<Row> textRows(Font font, Collection<String> lines, int color) {
        List<Row> out = new ArrayList<>();
        for (String line : lines) {
            List<String> wrapped = ItemBrowserScreen.wrap(font, line, PANEL_W - 36);
            for (int i = 0; i < wrapped.size(); i++) {
                out.add(text((i == 0 ? "" : "  ") + wrapped.get(i), color));
            }
        }
        return out;
    }

    /** A message plus a link when a module is off, so the player can turn it on right there. */
    protected final Row moduleOffRow(String moduleId, String what) {
        return item(what + " is off.", Link.of("turn on", () -> report(core.actions().module(moduleId,
                dev.heartbrokxn.skytop.core.actions.Actions.ModuleOp.ON))));
    }

    // ---- geometry ----

    protected final int left() {
        return (this.width - PANEL_W) / 2;
    }

    private int top() {
        return 12;
    }

    private int panelH() {
        return this.height - 24;
    }

    private int backY() {
        return top() + panelH() - 26;
    }

    private int controlsTop(int lines) {
        return backY() - 4 - lines * CONTROL_LINE_H;
    }

    private int statusY(int lines) {
        return controlsTop(lines) - 12;
    }

    private int bodyTop() {
        return top() + 26;
    }

    private int bodyBottom(int lines) {
        return statusY(lines) - 3;
    }

    private int controlLines;

    @Override
    protected void init() {
        super.init();
        fields.clear();
        buttons.clear();
        Controls c = new Controls();
        controls(c);
        controlLines = c.lines();
        Font f = this.getFont();
        int[] xs = new int[Math.max(1, controlLines)];
        java.util.Arrays.fill(xs, left() + 10);
        for (Controls.Spec spec : c.specs) {
            int x = xs[spec.line()];
            int y = controlsTop(controlLines) + spec.line() * CONTROL_LINE_H;
            if (spec.field()) {
                EditBox box = new EditBox(f, x, y + 1, spec.width(), 18, Component.literal(spec.label()));
                box.setMaxLength(spec.maxLength());
                box.setHint(Component.literal(spec.label()));
                this.addRenderableWidget(box);
                fields.add(box);
            } else {
                Runnable action = spec.action();
                Button button = Button.builder(Component.literal(spec.label()), b -> action.run())
                        .bounds(x, y, spec.width(), 20).build();
                this.addRenderableWidget(button);
                buttons.add(new Placed(button, spec.dynamicLabel(), spec.enabled()));
            }
            xs[spec.line()] = x + spec.width() + 4;
        }
        this.addRenderableWidget(Button.builder(Component.literal("Back"), b -> this.onClose())
                .bounds(left() + 10, backY(), 70, 20).build());
    }

    // ---- rendering ----

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // drawn in extractRenderState so that panel and widgets keep a known order
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        Font f = this.getFont();
        g.fill(0, 0, this.width, this.height, Ui.DIM);
        Ui.panel(g, left(), top(), PANEL_W, panelH());
        String title = pageTitle;
        g.text(f, title, left() + 8, top() + 8, Ui.ACCENT, true);
        g.text(f, Ui.trim(f, subtitle(), PANEL_W - 24 - f.width(title)), left() + 8 + f.width(title) + 8, top() + 8,
                Ui.MUTED, false);

        List<Row> rows = rows(f);
        int bottom = bodyBottom(controlLines);
        int total = 0;
        for (Row r : rows) {
            total += r.height();
        }
        int max = Math.max(0, total - (bottom - bodyTop()));
        scroll = Math.max(0, Math.min(scroll, max));
        int x = left() + 10;
        int w = PANEL_W - 20;
        int y = bodyTop() - scroll;
        g.enableScissor(left() + 4, bodyTop(), left() + PANEL_W - 4, bottom);
        try {
            for (Row r : rows) {
                if (y + r.height() >= bodyTop() && y <= bottom) {
                    boolean hover = Ui.inside(mx, my, x, y, w, r.height()) && my >= bodyTop() && my < bottom;
                    drawRow(g, f, r, x, y, w, hover, mx, my);
                }
                y += r.height();
            }
        } finally {
            g.disableScissor();
        }
        if (max > 0) {
            int track = bottom - bodyTop();
            int thumb = Math.max(14, track * track / (track + max));
            int ty = bodyTop() + (track - thumb) * scroll / max;
            Ui.roundRect(g, left() + PANEL_W - 7, ty, 3, thumb, 1, Ui.BORDER);
        }

        String message = status;
        if (!message.isEmpty()) {
            String dots = loading ? ".".repeat((int) (System.currentTimeMillis() / 400 % 4)) : "";
            g.text(f, Ui.trim(f, message, PANEL_W - 24) + dots, left() + 10, statusY(controlLines) + 1, statusColor, false);
        }
        for (Placed p : buttons) {
            p.button().active = p.enabled().getAsBoolean();
            if (p.label() != null) {
                p.button().setMessage(Component.literal(p.label().get()));
            }
        }
        super.extractRenderState(g, mx, my, pt);
    }

    private void drawRow(GuiGraphicsExtractor g, Font f, Row r, int x, int y, int w, boolean hover, int mx, int my) {
        switch (r.kind()) {
            case HEADING -> {
                Ui.roundRect(g, x, y + 2, w, 14, 4, 0xFF222438);
                g.text(f, r.text(), x + 6, y + 5, Ui.ACCENT, false);
            }
            case TEXT -> g.text(f, r.text(), x + 8, y + 2, r.color(), false);
            case ITEM -> {
                if (hover) {
                    Ui.roundRect(g, x, y, w, ROW_H, 4, Ui.HOVER);
                }
                int linksW = 0;
                for (Link l : r.links()) {
                    linksW += f.width(l.label()) + 14;
                }
                g.text(f, Ui.trim(f, r.text(), w - 16 - linksW), x + 8, y + 3, r.color(), false);
                int lx = x + w - 6;
                for (int i = r.links().size() - 1; i >= 0; i--) {
                    Link l = r.links().get(i);
                    int lw = f.width(l.label());
                    lx -= lw;
                    boolean over = Ui.inside(mx, my, lx - 3, y, lw + 6, ROW_H);
                    if (over) {
                        Ui.roundRect(g, lx - 3, y + 1, lw + 6, ROW_H - 2, 3, 0x30FFFFFF);
                    }
                    g.text(f, l.label(), lx, y + 3, l.color(), false);
                    lx -= 8;
                }
            }
        }
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        double mx = event.x();
        double my = event.y();
        int bottom = bodyBottom(controlLines);
        if (my < bodyTop() || my >= bottom || mx < left() + 10 || mx >= left() + PANEL_W - 10) {
            return false;
        }
        Font f = this.getFont();
        int x = left() + 10;
        int w = PANEL_W - 20;
        int y = bodyTop() - scroll;
        for (Row r : rows(f)) {
            if (my >= y && my < y + r.height()) {
                int lx = x + w - 6;
                for (int i = r.links().size() - 1; i >= 0; i--) {
                    Link l = r.links().get(i);
                    int lw = f.width(l.label());
                    lx -= lw;
                    if (mx >= lx - 3 && mx < lx + lw + 3) {
                        l.action().run();
                        return true;
                    }
                    lx -= 8;
                }
                return false;
            }
            y += r.height();
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        for (int i = 0; i < fields.size(); i++) {
            EditBox box = fields.get(i);
            if (box.isFocused() && !event.isEscape()) {
                if (event.isConfirmation()) {
                    onSubmit(i);
                    return true;
                }
                if (box.keyPressed(event)) {
                    return true;
                }
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        for (EditBox box : fields) {
            if (box.isFocused() && box.charTyped(event)) {
                return true;
            }
        }
        return super.charTyped(event);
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
