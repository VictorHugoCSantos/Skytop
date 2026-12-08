package dev.heartbrokxn.skytop.platform.screen;

import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.module.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The Skytop home screen, opened by {@code /skytop}, {@code /st} and the menu key. A grid of cards, one per area;
 * each card leads to a page that offers everything the matching chat commands offer, and then some. Nothing here
 * changes anything by itself, and the cards show live state (how many modules are on, how many waypoints exist).
 */
public final class HomeScreen extends Screen {

    private static final int PANEL_W = 400;
    private static final int COLS = 3;
    private static final int GAP = 6;
    private static final int CARD_H = 48;

    private record Card(String title, String description, Supplier<String> status, Function<Screen, Screen> target) {}

    private final SkytopCore core;
    private final List<Card> cards;
    private int scroll;

    public HomeScreen(SkytopCore core) {
        super(Component.literal("Skytop"));
        this.core = core;
        this.cards = List.of(
                new Card("Modules", "Switches and every setting", this::moduleSummary, s -> new MenuScreen(core, s)),
                new Card("Overview", "Welcome and live data", () -> "mayor, Fire Sales", s -> new DashboardScreen(core, s)),
                new Card("HUD", "Layouts and elements", () -> "layout: " + core.layouts().activeName(),
                        s -> new HudPage(core, s)),
                new Card("Bazaar", "Prices and flip ledger", () -> core.bazaar().tracked.get().size() + " tracked"
                        + (core.bazaar().isEnabled() ? "" : ", module off"), s -> new BazaarPage(core, s)),
                new Card("Slayer", "Quest statistics", () -> onOff(core.slayer()), s -> new SlayerPage(core, s)),
                new Card("Diana", "Mythological Ritual hunt", () -> onOff(core.diana()), s -> new DianaPage(core, s)),
                new Card("Waypoints", "Saved places", () -> core.waypoints().store().all().size() + " saved",
                        s -> new WaypointsPage(core, s)),
                new Card("Shortcuts", "One key, one command", () -> core.shortcuts().all().size() + " defined",
                        s -> new ShortcutScreen(core, s)),
                new Card("Profile viewer", "SkyBlock profile of any player",
                        () -> core.profiles().keys().present() ? "API key set" : "needs your API key",
                        s -> new ProfileViewerScreen(core, s, "")),
                new Card("Item browser", "Search every SkyBlock item", () -> onOff(core.itemBrowser()),
                        s -> new ItemBrowserScreen(core, s)),
                new Card("Data and cache", "Downloads stored locally", () -> "refresh or clear",
                        s -> new DataPage(core, s)),
                new Card("Config", "Reload, reset, backups", () -> "skytop.json", s -> new ConfigPage(core, s)),
                new Card("Diagnostics", "Doctor, security, updates", () -> "version " + SkytopCore.VERSION,
                        s -> new DiagnosticsPage(core, s)));
    }

    private static String onOff(Module m) {
        return m.isEnabled() ? "on" : "off";
    }

    private String moduleSummary() {
        int on = 0;
        int total = 0;
        for (Module m : core.modules().all()) {
            if (!m.isAlwaysOn()) {
                total++;
                if (m.isEnabled()) {
                    on++;
                }
            }
        }
        return on + " of " + total + " on";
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

    private int cardW() {
        return (PANEL_W - 20 - GAP * (COLS - 1)) / COLS;
    }

    private boolean showWelcome() {
        return core.isFirstRun() || core.modules().all().stream().noneMatch(m -> !m.isAlwaysOn() && m.isEnabled());
    }

    private List<String> welcomeLines(Font f) {
        return ItemBrowserScreen.wrap(f, "Welcome to Skytop. Every optional module starts OFF, so nothing runs until "
                + "you choose. Open Modules to turn on only what you want. Everything you can do here can also be "
                + "typed in chat as /skytop <something>; see /skytop help.", PANEL_W - 28);
    }

    /** Height of the welcome block, 0 when it is not shown. */
    private int welcomeHeight(Font f) {
        return showWelcome() ? welcomeLines(f).size() * 10 + 8 : 0;
    }

    private int gridHeight() {
        int rows = (cards.size() + COLS - 1) / COLS;
        return rows * (CARD_H + GAP);
    }

    @Override
    protected void init() {
        super.init();
        this.addRenderableWidget(Button.builder(Component.literal("Close"), b -> this.onClose())
                .bounds(left() + PANEL_W - 70, top() + panelH() + 4, 70, 20).build());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // drawn in extractRenderState
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        Font f = this.getFont();
        g.fill(0, 0, this.width, this.height, Ui.DIM);
        Ui.panel(g, left(), top(), PANEL_W, panelH());
        String title = "Skytop " + SkytopCore.VERSION;
        g.text(f, title, left() + 8, top() + 8, Ui.ACCENT, true);
        g.text(f, "by Heartbrokxn  |  /skytop or /st", left() + 8 + f.width(title) + 8, top() + 8, Ui.MUTED, false);

        int welcome = welcomeHeight(f);
        int max = Math.max(0, welcome + gridHeight() - (bodyBottom() - bodyTop()));
        scroll = Math.max(0, Math.min(scroll, max));
        g.enableScissor(left() + 4, bodyTop(), left() + PANEL_W - 4, bodyBottom());
        try {
            int y = bodyTop() - scroll;
            if (welcome > 0) {
                int ty = y;
                for (String line : welcomeLines(f)) {
                    g.text(f, line, left() + 14, ty + 2, Ui.MUTED, false);
                    ty += 10;
                }
            }
            for (int i = 0; i < cards.size(); i++) {
                int cx = cardX(i);
                int cy = y + welcome + (i / COLS) * (CARD_H + GAP);
                if (cy + CARD_H < bodyTop() || cy > bodyBottom()) {
                    continue;
                }
                boolean hover = Ui.inside(mx, my, cx, cy, cardW(), CARD_H) && my >= bodyTop() && my < bodyBottom();
                drawCard(g, f, cards.get(i), cx, cy, hover);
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

    private int cardX(int index) {
        return left() + 10 + (index % COLS) * (cardW() + GAP);
    }

    private void drawCard(GuiGraphicsExtractor g, Font f, Card card, int x, int y, boolean hover) {
        Ui.roundRect(g, x, y, cardW(), CARD_H, 5, hover ? 0xFF34374F : 0xFF252740);
        g.text(f, card.title(), x + 7, y + 6, Ui.ACCENT, false);
        g.text(f, Ui.trim(f, card.description(), cardW() - 12), x + 7, y + 19, Ui.TEXT, false);
        g.text(f, Ui.trim(f, card.status().get(), cardW() - 12), x + 7, y + 33, Ui.MUTED, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        double mx = event.x();
        double my = event.y();
        if (my < bodyTop() || my >= bodyBottom()) {
            return false;
        }
        int welcome = welcomeHeight(this.getFont());
        for (int i = 0; i < cards.size(); i++) {
            int cy = bodyTop() - scroll + welcome + (i / COLS) * (CARD_H + GAP);
            if (Ui.inside(mx, my, cardX(i), cy, cardW(), CARD_H)) {
                Minecraft.getInstance().setScreenAndShow(cards.get(i).target().apply(this));
                return true;
            }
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
        Minecraft.getInstance().setScreenAndShow(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
