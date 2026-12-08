package dev.heartbrokxn.skytop.platform.screen;

import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.items.CategoryTree;
import dev.heartbrokxn.skytop.core.items.ItemBrowserModel;
import dev.heartbrokxn.skytop.core.items.ItemCatalog;
import dev.heartbrokxn.skytop.core.items.ItemEntry;
import dev.heartbrokxn.skytop.core.items.Rarity;
import dev.heartbrokxn.skytop.core.items.ItemService;
import dev.heartbrokxn.skytop.core.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Hierarchical SkyBlock item browser. Left: search, rarity chips, group filter and either the expandable
 * category tree or a paged icon grid. Right: details of the selected item with related items. All state lives
 * in {@link ItemBrowserModel}; this class only draws and forwards clicks. Only the visible slice of the tree or
 * the current page is drawn, so thousands of items cost no more than a few dozen.
 */
public final class ItemBrowserScreen extends Screen {

    private static final int PANEL_W = 460;
    private static final int LIST_W = 292;
    private static final int DETAIL_W = 144;
    private static final int ROW_H = 12;
    private static final int CELL = 22;
    private static final Rarity[] CHIPS = {Rarity.COMMON, Rarity.UNCOMMON, Rarity.RARE, Rarity.EPIC,
            Rarity.LEGENDARY, Rarity.MYTHIC, Rarity.SPECIAL};

    private final SkytopCore core;
    private final Screen parent;
    private final ItemBrowserModel model;
    private EditBox search;
    private int treeScroll;
    private Button enableButton;
    private Button refreshButton;
    private volatile boolean refreshing;

    public ItemBrowserScreen(SkytopCore core, Screen parent) {
        super(Component.literal("Skytop item browser"));
        this.core = core;
        this.parent = parent;
        this.model = core.itemBrowser().model();
    }

    private int left() {
        return (this.width - PANEL_W) / 2;
    }

    private int top() {
        return 12;
    }

    private int panelH() {
        return Math.max(190, this.height - 54);
    }

    private int listX() {
        return left() + 8;
    }

    private int detailX() {
        return listX() + LIST_W + 8;
    }

    private int areaTop() {
        return top() + 62;
    }

    private int areaBottom() {
        return top() + panelH() - 22;
    }

    @Override
    protected void init() {
        super.init();
        Font f = this.getFont();
        search = new EditBox(f, listX(), top() + 22, LIST_W - 96, 16, Component.literal("Search"));
        search.setMaxLength(60);
        search.setHint(Component.literal("Search name or id"));
        search.setValue(model.text());
        search.setResponder(text -> {
            model.setText(text);
            treeScroll = 0;
        });
        this.addRenderableWidget(search);
        int by = top() + panelH() + 4;
        this.addRenderableWidget(Button.builder(Component.literal("Back"), b -> this.onClose())
                .bounds(left(), by, 70, 20).build());
        refreshButton = Button.builder(Component.literal("Refresh data"), b -> refreshData())
                .bounds(left() + 74, by, 84, 20).build();
        this.addRenderableWidget(refreshButton);
        this.addRenderableWidget(Button.builder(Component.literal("Clear filters"), b -> {
            model.clearFilters();
            search.setValue("");
            treeScroll = 0;
        }).bounds(left() + 162, by, 84, 20).build());
        enableButton = Button.builder(Component.literal("Turn on item browser"), b -> {
            core.modules().setEnabled("itembrowser", true);
            core.requestSave();
        }).bounds(listX() + 60, areaTop() + 30, 150, 20).build();
        this.addRenderableWidget(enableButton);
    }

    private void refreshData() {
        if (refreshing || !core.itemBrowser().isEnabled()) {
            return;
        }
        refreshing = true;
        CompletableFuture.runAsync(core.items()::refreshNow).whenComplete((v, t) -> refreshing = false);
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
        g.text(f, "Item browser", left() + 8, top() + 8, Ui.ACCENT, true);
        boolean on = core.itemBrowser().isEnabled();
        enableButton.visible = !on;
        refreshButton.active = on && !refreshing;
        search.visible = on;
        ItemService.Status st = core.items().status();
        if (on) {
            ItemCatalog catalog = model.catalog();
            String info = catalog.isEmpty() ? st.message() : catalog.size() + " items" + (st.stale() ? " (older data)" : "");
            g.text(f, info, left() + PANEL_W - 8 - f.width(info), top() + 8, st.stale() ? Ui.MUTED : Ui.GOOD, false);
        }
        if (!on) {
            g.text(f, "The item browser is off.", listX() + 8, areaTop() + 6, Ui.TEXT, false);
            g.text(f, "Turning it on loads the item list (about 4 MB, cached on disk).", listX() + 8, areaTop() + 16, Ui.MUTED, false);
            super.extractRenderState(g, mx, my, pt);
            return;
        }
        drawFilters(g, f, mx, my);
        List<String> tip = null;
        if (model.catalog().isEmpty()) {
            g.text(f, trim(f, st.message(), LIST_W), listX() + 2, areaTop() + 6, Ui.MUTED, false);
        } else if (model.view() == ItemBrowserModel.View.TREE) {
            drawTree(g, f, mx, my);
        } else {
            tip = drawGrid(g, f, mx, my);
        }
        g.fill(detailX() - 4, top() + 22, detailX() - 3, top() + panelH() - 6, Ui.BORDER);
        drawDetails(g, f, mx, my);
        super.extractRenderState(g, mx, my, pt);
        if (tip != null) {
            Ui.tooltip(g, f, tip, mx, my, this.width, this.height);
        }
    }

    private int[] chipXs(Font f) {
        int[] xs = new int[CHIPS.length];
        int x = listX();
        for (int i = 0; i < CHIPS.length; i++) {
            xs[i] = x;
            x += chipW(f, CHIPS[i].label()) + 3;
        }
        return xs;
    }

    private static int chipW(Font f, String label) {
        return f.width(label) + 8;
    }

    private void drawFilters(GuiGraphicsExtractor g, Font f, int mx, int my) {
        int cy = top() + 42;
        int[] xs = chipXs(f);
        for (int i = 0; i < CHIPS.length; i++) {
            int w = chipW(f, CHIPS[i].label());
            Ui.chip(g, f, CHIPS[i].label(), xs[i], cy, w, model.hasRarityFilter(CHIPS[i]), Ui.inside(mx, my, xs[i], cy, w, 12));
        }
        int gy = top() + 22;
        int vx = listX() + LIST_W - 90;
        boolean tree = model.view() == ItemBrowserModel.View.TREE;
        Ui.chip(g, f, "Tree", vx, gy + 2, 42, tree, Ui.inside(mx, my, vx, gy + 2, 42, 12));
        Ui.chip(g, f, "Grid", vx + 46, gy + 2, 42, !tree, Ui.inside(mx, my, vx + 46, gy + 2, 42, 12));
        String group = "Group: " + (model.topGroup().isEmpty() ? "All" : model.topGroup());
        Ui.chip(g, f, group, listX(), top() + 56 - 1, Math.min(150, f.width(group) + 10), !model.topGroup().isEmpty(),
                Ui.inside(mx, my, listX(), top() + 55, Math.min(150, f.width(group) + 10), 12));
        if (tree) {
            int ex = listX() + LIST_W - 96;
            Ui.chip(g, f, "Expand", ex, top() + 55, 46, false, Ui.inside(mx, my, ex, top() + 55, 46, 12));
            Ui.chip(g, f, "Collapse", ex + 50, top() + 55, 46, false, Ui.inside(mx, my, ex + 50, top() + 55, 46, 12));
        }
    }

    private int treeVisibleRows() {
        return Math.max(1, (areaBottom() - areaTop() - 4) / ROW_H);
    }

    private void drawTree(GuiGraphicsExtractor g, Font f, int mx, int my) {
        List<CategoryTree.Row> rows = model.rows();
        int visible = treeVisibleRows();
        treeScroll = Math.max(0, Math.min(treeScroll, Math.max(0, rows.size() - visible)));
        if (rows.isEmpty()) {
            g.text(f, "No items match.", listX() + 2, areaTop() + 6, Ui.MUTED, false);
            return;
        }
        String selectedId = model.selected().map(ItemEntry::id).orElse("");
        g.enableScissor(listX(), areaTop(), listX() + LIST_W, areaBottom());
        try {
            for (int i = 0; i < visible && treeScroll + i < rows.size(); i++) {
                CategoryTree.Row r = rows.get(treeScroll + i);
                int y = areaTop() + 2 + i * ROW_H;
                int x = listX() + 2 + r.depth() * 10;
                boolean hover = Ui.inside(mx, my, listX(), y, LIST_W, ROW_H) && my >= areaTop() && my < areaBottom();
                if (r.isItem()) {
                    boolean sel = r.item().id().equals(selectedId);
                    if (sel) {
                        Ui.roundRect(g, listX(), y, LIST_W, ROW_H, 3, Ui.SELECTED);
                    } else if (hover) {
                        Ui.roundRect(g, listX(), y, LIST_W, ROW_H, 3, Ui.HOVER);
                    }
                    g.text(f, trim(f, r.item().name(), LIST_W - 12 - r.depth() * 10), x + 4, y + 2, Ui.rarityColor(r.item().rarity()), false);
                } else {
                    if (hover) {
                        Ui.roundRect(g, listX(), y, LIST_W, ROW_H, 3, Ui.HOVER);
                    }
                    String label = (r.expanded() ? "v " : "> ") + r.node().label();
                    String count = String.valueOf(r.node().count());
                    g.text(f, label, x, y + 2, r.depth() == 0 ? Ui.ACCENT : Ui.TEXT, false);
                    g.text(f, count, listX() + LIST_W - 6 - f.width(count), y + 2, Ui.MUTED, false);
                }
            }
        } finally {
            g.disableScissor();
        }
        if (rows.size() > visible) {
            int trackH = areaBottom() - areaTop() - 4;
            int thumbH = Math.max(12, trackH * visible / rows.size());
            int thumbY = areaTop() + 2 + (trackH - thumbH) * treeScroll / Math.max(1, rows.size() - visible);
            Ui.roundRect(g, listX() + LIST_W - 3, thumbY, 3, thumbH, 1, Ui.BORDER);
        }
    }

    private int gridCols() {
        return Math.max(1, LIST_W / CELL);
    }

    private int gridRows() {
        return Math.max(1, (areaBottom() - areaTop() - 18) / CELL);
    }

    /** @return tooltip lines for the hovered cell, or null */
    private List<String> drawGrid(GuiGraphicsExtractor g, Font f, int mx, int my) {
        model.setPageSize(gridCols() * gridRows());
        List<ItemEntry> items = model.pageItems();
        List<String> tip = null;
        String selectedId = model.selected().map(ItemEntry::id).orElse("");
        for (int i = 0; i < items.size(); i++) {
            ItemEntry e = items.get(i);
            int cx = listX() + (i % gridCols()) * CELL;
            int cy = areaTop() + 2 + (i / gridCols()) * CELL;
            boolean hover = Ui.inside(mx, my, cx, cy, CELL - 2, CELL - 2);
            Ui.roundRect(g, cx, cy, CELL - 2, CELL - 2, 3, e.id().equals(selectedId) ? Ui.SELECTED : hover ? 0xFF33364C : 0xFF222438);
            Ui.border(g, cx, cy, CELL - 2, 1, Ui.rarityColor(e.rarity()));
            Optional<ItemStack> icon = ItemIcons.iconFor(e);
            if (icon.isPresent()) {
                g.item(icon.get(), cx + 2, cy + 2);
            } else {
                String letter = e.name().isEmpty() ? "?" : e.name().substring(0, 1).toUpperCase();
                g.text(f, letter, cx + (CELL - 2 - f.width(letter)) / 2, cy + 6, Ui.rarityColor(e.rarity()), false);
            }
            if (hover) {
                tip = new ArrayList<>();
                tip.add(e.name());
                tip.add(e.rarity().label() + (e.hasCategory() ? " - " + Text.titleFromId(e.category()) : ""));
                tip.add(e.id());
            }
        }
        if (items.isEmpty()) {
            g.text(f, "No items match.", listX() + 2, areaTop() + 6, Ui.MUTED, false);
        }
        int py = areaBottom() - 14;
        String pager = (model.page() + 1) + " / " + model.pageCount();
        Ui.chip(g, f, "<", listX() + LIST_W / 2 - 50, py, 20, false, Ui.inside(mx, my, listX() + LIST_W / 2 - 50, py, 20, 12));
        g.text(f, pager, listX() + LIST_W / 2 - f.width(pager) / 2, py + 2, Ui.TEXT, false);
        Ui.chip(g, f, ">", listX() + LIST_W / 2 + 30, py, 20, false, Ui.inside(mx, my, listX() + LIST_W / 2 + 30, py, 20, 12));
        String count = model.results().size() + " items";
        g.text(f, count, listX() + LIST_W - f.width(count), py + 2, Ui.MUTED, false);
        return tip;
    }

    private void drawDetails(GuiGraphicsExtractor g, Font f, int mx, int my) {
        int x = detailX();
        int y = top() + 24;
        Optional<ItemEntry> sel = model.selected();
        if (sel.isEmpty()) {
            g.text(f, "Select an item", x, y, Ui.MUTED, false);
            g.text(f, "to see its details.", x, y + 10, Ui.MUTED, false);
            return;
        }
        ItemEntry e = sel.get();
        g.enableScissor(x, top() + 22, x + DETAIL_W, top() + panelH() - 6);
        try {
            Optional<ItemStack> icon = ItemIcons.iconFor(e);
            if (icon.isPresent()) {
                g.item(icon.get(), x, y);
            }
            int tx = icon.isPresent() ? x + 20 : x;
            for (String line : wrap(f, e.name(), DETAIL_W - (tx - x))) {
                g.text(f, line, tx, y + 2, Ui.rarityColor(e.rarity()), true);
                y += 10;
            }
            y = Math.max(y, top() + 24 + 18) + 4;
            String[] group = core.itemBrowser().model().catalog().groupOf(e);
            y = line(g, f, x, y, e.rarity().label(), Ui.rarityColor(e.rarity()));
            y = line(g, f, x, y, group[0] + " > " + group[1], Ui.MUTED);
            y = line(g, f, x, y, "ID: " + e.id(), Ui.MUTED);
            if (!e.material().isEmpty()) {
                y = line(g, f, x, y, "Material: " + e.material(), Ui.MUTED);
            }
            if (e.hasNpcPrice()) {
                y = line(g, f, x, y, "NPC sells for " + Text.compactNumber(e.npcSellPrice()), Ui.TEXT);
            }
            if (!e.obtainment().isEmpty()) {
                y = line(g, f, x, y, "Obtain: " + e.obtainment(), Ui.TEXT);
            }
            if (!e.stats().isEmpty()) {
                y += 3;
                for (var s : e.stats().entrySet()) {
                    String v = s.getValue() == Math.rint(s.getValue()) ? String.valueOf((long) (double) s.getValue()) : String.valueOf(s.getValue());
                    y = line(g, f, x, y, Text.titleFromId(s.getKey().toUpperCase()) + ": " + v, Ui.GOOD);
                }
            }
            if (core.itemBrowser().showDescriptions.on() && !e.description().isEmpty()) {
                y += 3;
                y = line(g, f, x, y, e.description(), Ui.MUTED);
            }
            y += 4;
            List<ItemEntry> related = model.related(6);
            if (!related.isEmpty()) {
                g.text(f, "Related", x, y, Ui.ACCENT, false);
                y += 11;
                for (ItemEntry r : related) {
                    boolean hover = Ui.inside(mx, my, x, y - 1, DETAIL_W, 11);
                    if (hover) {
                        Ui.roundRect(g, x, y - 1, DETAIL_W, 11, 3, Ui.HOVER);
                    }
                    g.text(f, trim(f, r.name(), DETAIL_W - 4), x + 2, y, Ui.rarityColor(r.rarity()), false);
                    y += 11;
                }
            }
        } finally {
            g.disableScissor();
        }
        if (model.canGoBack()) {
            int by = top() + panelH() - 20;
            Ui.chip(g, f, "< Previous item", x, by, DETAIL_W, false, Ui.inside(mx, my, x, by, DETAIL_W, 12));
        }
    }

    private int line(GuiGraphicsExtractor g, Font f, int x, int y, String text, int color) {
        for (String l : wrap(f, text, DETAIL_W)) {
            g.text(f, l, x, y, color, false);
            y += 10;
        }
        return y;
    }

    static List<String> wrap(Font f, String text, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split(" ")) {
            String next = cur.length() == 0 ? word : cur + " " + word;
            if (f.width(next) <= width || cur.length() == 0) {
                cur = new StringBuilder(next);
            } else {
                out.add(cur.toString());
                cur = new StringBuilder(word);
            }
            while (f.width(cur.toString()) > width && cur.length() > 1) {
                int cut = cur.length() - 1;
                while (cut > 1 && f.width(cur.substring(0, cut)) > width) {
                    cut--;
                }
                out.add(cur.substring(0, cut));
                cur = new StringBuilder(cur.substring(cut));
            }
        }
        if (cur.length() > 0) {
            out.add(cur.toString());
        }
        return out.size() > 12 ? out.subList(0, 12) : out;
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
        if (!core.itemBrowser().isEnabled()) {
            return false;
        }
        double mx = event.x();
        double my = event.y();
        Font f = this.getFont();
        int[] xs = chipXs(f);
        int cy = top() + 42;
        for (int i = 0; i < CHIPS.length; i++) {
            if (Ui.inside(mx, my, xs[i], cy, chipW(f, CHIPS[i].label()), 12)) {
                model.toggleRarity(CHIPS[i]);
                treeScroll = 0;
                return true;
            }
        }
        int gy = top() + 24;
        int vx = listX() + LIST_W - 90;
        if (Ui.inside(mx, my, vx, gy, 42, 12)) {
            model.setView(ItemBrowserModel.View.TREE);
            return true;
        }
        if (Ui.inside(mx, my, vx + 46, gy, 42, 12)) {
            model.setView(ItemBrowserModel.View.GRID);
            return true;
        }
        if (Ui.inside(mx, my, listX(), top() + 55, 150, 12)) {
            cycleGroup(event.button() == 1 ? -1 : 1);
            return true;
        }
        boolean tree = model.view() == ItemBrowserModel.View.TREE;
        if (tree) {
            int ex = listX() + LIST_W - 96;
            if (Ui.inside(mx, my, ex, top() + 55, 46, 12)) {
                model.expandAll();
                return true;
            }
            if (Ui.inside(mx, my, ex + 50, top() + 55, 46, 12)) {
                model.collapseAll();
                treeScroll = 0;
                return true;
            }
        }
        if (model.canGoBack() && Ui.inside(mx, my, detailX(), top() + panelH() - 20, DETAIL_W, 12)) {
            model.back();
            return true;
        }
        if (clickRelated(mx, my)) {
            return true;
        }
        if (Ui.inside(mx, my, listX(), areaTop(), LIST_W, areaBottom() - areaTop())) {
            return tree ? clickTree(mx, my) : clickGrid(mx, my);
        }
        return false;
    }

    private boolean clickTree(double mx, double my) {
        int index = treeScroll + (int) ((my - areaTop() - 2) / ROW_H);
        List<CategoryTree.Row> rows = model.rows();
        if (index < 0 || index >= rows.size()) {
            return false;
        }
        CategoryTree.Row r = rows.get(index);
        if (r.isItem()) {
            model.select(r.item().id());
        } else {
            model.toggleNode(r.node().key());
        }
        return true;
    }

    private boolean clickGrid(double mx, double my) {
        int py = areaBottom() - 14;
        int cx = listX() + LIST_W / 2;
        if (Ui.inside(mx, my, cx - 50, py, 20, 12)) {
            model.setPage(model.page() - 1);
            return true;
        }
        if (Ui.inside(mx, my, cx + 30, py, 20, 12)) {
            model.setPage(model.page() + 1);
            return true;
        }
        int col = (int) ((mx - listX()) / CELL);
        int row = (int) ((my - areaTop() - 2) / CELL);
        if (col < 0 || col >= gridCols() || row < 0 || row >= gridRows()) {
            return false;
        }
        List<ItemEntry> items = model.pageItems();
        int index = row * gridCols() + col;
        if (index < items.size()) {
            model.select(items.get(index).id());
            return true;
        }
        return false;
    }

    private boolean clickRelated(double mx, double my) {
        // Related rows are laid out dynamically; recompute their positions the same way drawDetails does.
        Optional<ItemEntry> sel = model.selected();
        if (sel.isEmpty() || mx < detailX() || mx >= detailX() + DETAIL_W) {
            return false;
        }
        Font f = this.getFont();
        ItemEntry e = sel.get();
        int x = detailX();
        int y = top() + 24;
        boolean icon = ItemIcons.iconFor(e).isPresent();
        y += wrap(f, e.name(), DETAIL_W - (icon ? 20 : 0)).size() * 10;
        y = Math.max(y, top() + 24 + 18) + 4;
        String[] group = model.catalog().groupOf(e);
        y += wrap(f, e.rarity().label(), DETAIL_W).size() * 10;
        y += wrap(f, group[0] + " > " + group[1], DETAIL_W).size() * 10;
        y += wrap(f, "ID: " + e.id(), DETAIL_W).size() * 10;
        if (!e.material().isEmpty()) {
            y += wrap(f, "Material: " + e.material(), DETAIL_W).size() * 10;
        }
        if (e.hasNpcPrice()) {
            y += wrap(f, "NPC sells for " + Text.compactNumber(e.npcSellPrice()), DETAIL_W).size() * 10;
        }
        if (!e.obtainment().isEmpty()) {
            y += wrap(f, "Obtain: " + e.obtainment(), DETAIL_W).size() * 10;
        }
        if (!e.stats().isEmpty()) {
            y += 3;
            for (var s : e.stats().entrySet()) {
                String v = s.getValue() == Math.rint(s.getValue()) ? String.valueOf((long) (double) s.getValue()) : String.valueOf(s.getValue());
                y += wrap(f, Text.titleFromId(s.getKey().toUpperCase()) + ": " + v, DETAIL_W).size() * 10;
            }
        }
        if (core.itemBrowser().showDescriptions.on() && !e.description().isEmpty()) {
            y += 3 + wrap(f, e.description(), DETAIL_W).size() * 10;
        }
        y += 4 + 11;
        for (ItemEntry r : model.related(6)) {
            if (my >= y - 1 && my < y + 10) {
                model.select(r.id());
                return true;
            }
            y += 11;
        }
        return false;
    }

    private void cycleGroup(int dir) {
        List<String> groups = new ArrayList<>();
        groups.add("");
        for (CategoryTree.Node n : model.catalog().isEmpty() ? List.<CategoryTree.Node>of()
                : CategoryTree.build(model.catalog().items(), model.catalog()).roots()) {
            groups.add(n.label());
        }
        int at = Math.max(0, groups.indexOf(model.topGroup()));
        model.setTopGroup(groups.get(Math.floorMod(at + dir, groups.size())));
        treeScroll = 0;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!core.itemBrowser().isEnabled() || mouseX >= detailX() - 4) {
            return false;
        }
        if (model.view() == ItemBrowserModel.View.TREE) {
            int max = Math.max(0, model.rows().size() - treeVisibleRows());
            treeScroll = Math.max(0, Math.min(treeScroll + (int) Math.round(-scrollY * 3), max));
        } else {
            model.setPage(model.page() + (scrollY < 0 ? 1 : -1));
        }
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
