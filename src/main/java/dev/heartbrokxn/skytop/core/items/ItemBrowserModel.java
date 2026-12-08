package dev.heartbrokxn.skytop.core.items;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Everything the item browser screen needs, with no drawing code: search text, filters, tree or grid view,
 * expand state, paging, selection and back navigation. Results, tree and rows are computed lazily and kept
 * until an input changes, so redrawing every frame costs nothing. Preferences (not the search text or the
 * selection) can be saved and restored.
 */
public final class ItemBrowserModel {

    public enum View { TREE, GRID }

    private static final int MAX_EXPANDED = 200;
    private static final int MAX_HISTORY = 30;
    /** While searching, groups open by themselves when there are at most this many matches. */
    private static final int AUTO_EXPAND_LIMIT = 400;

    private ItemCatalog catalog = ItemCatalog.empty();
    private ItemSearch search = new ItemSearch(catalog);
    private String text = "";
    private final Set<Rarity> rarities = EnumSet.noneOf(Rarity.class);
    private String topGroup = "";
    private ItemQuery.Sort sort = ItemQuery.Sort.NAME;
    private View view = View.TREE;
    private final Set<String> expanded = new LinkedHashSet<>();
    private String selectedId = "";
    private final Deque<String> history = new ArrayDeque<>();
    private int page;
    private int pageSize = 48;

    private List<ItemEntry> results;
    private CategoryTree tree;
    private List<CategoryTree.Row> rows;

    public synchronized void setCatalog(ItemCatalog next) {
        catalog = next == null ? ItemCatalog.empty() : next;
        search = new ItemSearch(catalog);
        if (!selectedId.isEmpty() && catalog.find(selectedId).isEmpty()) {
            selectedId = "";
        }
        history.removeIf(id -> catalog.find(id).isEmpty());
        invalidate();
    }

    public synchronized ItemCatalog catalog() {
        return catalog;
    }

    private void invalidate() {
        results = null;
        tree = null;
        rows = null;
        page = Math.max(0, page);
    }

    // ---- query ----

    public synchronized String text() {
        return text;
    }

    public synchronized void setText(String value) {
        String v = value == null ? "" : value.strip();
        if (v.length() > 60) {
            v = v.substring(0, 60);
        }
        if (!v.equals(text)) {
            text = v;
            page = 0;
            invalidate();
        }
    }

    public synchronized boolean hasRarityFilter(Rarity r) {
        return rarities.contains(r);
    }

    public synchronized void toggleRarity(Rarity r) {
        if (!rarities.remove(r)) {
            rarities.add(r);
        }
        page = 0;
        invalidate();
    }

    public synchronized String topGroup() {
        return topGroup;
    }

    /** Restricts the list to one parent group; an empty string shows everything. */
    public synchronized void setTopGroup(String group) {
        String g = group == null ? "" : group;
        if (!g.equals(topGroup)) {
            topGroup = g;
            page = 0;
            invalidate();
        }
    }

    public synchronized ItemQuery.Sort sort() {
        return sort;
    }

    public synchronized void setSort(ItemQuery.Sort s) {
        if (s != null && s != sort) {
            sort = s;
            page = 0;
            invalidate();
        }
    }

    public synchronized void clearFilters() {
        text = "";
        rarities.clear();
        topGroup = "";
        page = 0;
        invalidate();
    }

    public synchronized boolean isFiltered() {
        return !text.isEmpty() || !rarities.isEmpty() || !topGroup.isEmpty();
    }

    public synchronized View view() {
        return view;
    }

    public synchronized void setView(View v) {
        if (v != null && v != view) {
            view = v;
            page = 0;
        }
    }

    // ---- results ----

    public synchronized List<ItemEntry> results() {
        if (results == null) {
            results = search.search(new ItemQuery(text, rarities, topGroup, sort));
        }
        return results;
    }

    public synchronized CategoryTree tree() {
        if (tree == null) {
            tree = CategoryTree.build(results(), catalog);
        }
        return tree;
    }

    /** Visible tree lines for the current expand state. */
    public synchronized List<CategoryTree.Row> rows() {
        if (rows == null) {
            Set<String> open = expanded;
            if (!text.isEmpty() && results().size() <= AUTO_EXPAND_LIMIT) {
                open = new LinkedHashSet<>(expanded);
                open.addAll(tree().allKeys());
            }
            rows = tree().rows(open);
        }
        return rows;
    }

    public synchronized void toggleNode(String key) {
        if (!expanded.remove(key)) {
            expanded.add(key);
            while (expanded.size() > MAX_EXPANDED) {
                expanded.remove(expanded.iterator().next());
            }
        }
        rows = null;
    }

    public synchronized boolean isExpanded(String key) {
        return expanded.contains(key);
    }

    public synchronized void expandAll() {
        expanded.clear();
        for (String k : tree().allKeys()) {
            if (expanded.size() < MAX_EXPANDED) {
                expanded.add(k);
            }
        }
        rows = null;
    }

    public synchronized void collapseAll() {
        expanded.clear();
        rows = null;
    }

    // ---- paging (grid view) ----

    public synchronized int pageSize() {
        return pageSize;
    }

    public synchronized void setPageSize(int size) {
        int s = Math.max(1, Math.min(size, 500));
        if (s != pageSize) {
            pageSize = s;
            page = 0;
        }
    }

    public synchronized int pageCount() {
        return Math.max(1, (results().size() + pageSize - 1) / pageSize);
    }

    public synchronized int page() {
        return Math.min(page, pageCount() - 1);
    }

    public synchronized void setPage(int p) {
        page = Math.max(0, Math.min(p, pageCount() - 1));
    }

    public synchronized List<ItemEntry> pageItems() {
        List<ItemEntry> all = results();
        int from = Math.min(all.size(), page() * pageSize);
        int to = Math.min(all.size(), from + pageSize);
        return all.subList(from, to);
    }

    // ---- selection and navigation ----

    public synchronized Optional<ItemEntry> selected() {
        return selectedId.isEmpty() ? Optional.empty() : catalog.find(selectedId);
    }

    /** Selects an item, opens its groups in the tree and remembers the previous one for {@link #back()}. */
    public synchronized boolean select(String id) {
        Optional<ItemEntry> found = catalog.find(id);
        if (found.isEmpty()) {
            return false;
        }
        String next = found.get().id();
        if (!selectedId.isEmpty() && !selectedId.equals(next)) {
            history.push(selectedId);
            while (history.size() > MAX_HISTORY) {
                history.removeLast();
            }
        }
        selectedId = next;
        String[] g = catalog.groupOf(found.get());
        expanded.add(g[0]);
        expanded.add(g[0] + "/" + g[1]);
        rows = null;
        return true;
    }

    public synchronized void clearSelection() {
        selectedId = "";
    }

    public synchronized boolean canGoBack() {
        return !history.isEmpty();
    }

    public synchronized boolean back() {
        while (!history.isEmpty()) {
            String prev = history.pop();
            if (catalog.find(prev).isPresent()) {
                selectedId = prev;
                rows = null;
                return true;
            }
        }
        return false;
    }

    /** Neighbours of the selected item in its own child group (alphabetically closest first). */
    public synchronized List<ItemEntry> related(int limit) {
        Optional<ItemEntry> sel = selected();
        if (sel.isEmpty() || limit <= 0) {
            return List.of();
        }
        String[] g = catalog.groupOf(sel.get());
        List<ItemEntry> group = new ArrayList<>();
        for (ItemEntry e : catalog.items()) {
            String[] eg = catalog.groupOf(e);
            if (eg[0].equals(g[0]) && eg[1].equals(g[1])) {
                group.add(e);
            }
        }
        int at = group.indexOf(sel.get());
        List<ItemEntry> out = new ArrayList<>();
        for (int d = 1; out.size() < limit && (at - d >= 0 || at + d < group.size()); d++) {
            if (at - d >= 0) {
                out.add(group.get(at - d));
            }
            if (out.size() < limit && at + d < group.size()) {
                out.add(group.get(at + d));
            }
        }
        return out;
    }

    // ---- preferences ----

    public synchronized JsonObject preferencesToJson() {
        JsonObject o = new JsonObject();
        o.addProperty("view", view.name());
        o.addProperty("sort", sort.name());
        o.addProperty("topGroup", topGroup);
        o.addProperty("pageSize", pageSize);
        JsonArray r = new JsonArray();
        for (Rarity x : rarities) {
            r.add(x.name());
        }
        o.add("rarities", r);
        JsonArray e = new JsonArray();
        for (String k : expanded) {
            e.add(k);
        }
        o.add("expanded", e);
        return o;
    }

    /** Restores saved preferences; anything invalid is ignored. */
    public synchronized void preferencesFromJson(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return;
        }
        JsonObject o = element.getAsJsonObject();
        try {
            view = View.valueOf(o.get("view").getAsString());
        } catch (RuntimeException ignored) {
            view = View.TREE;
        }
        try {
            sort = ItemQuery.Sort.valueOf(o.get("sort").getAsString());
        } catch (RuntimeException ignored) {
            sort = ItemQuery.Sort.NAME;
        }
        try {
            String g = o.get("topGroup").getAsString();
            topGroup = g.length() <= 40 ? g : "";
        } catch (RuntimeException ignored) {
            topGroup = "";
        }
        try {
            pageSize = Math.max(1, Math.min(o.get("pageSize").getAsInt(), 500));
        } catch (RuntimeException ignored) {
            pageSize = 48;
        }
        rarities.clear();
        expanded.clear();
        try {
            for (JsonElement x : o.getAsJsonArray("rarities")) {
                Rarity r = Rarity.parse(x.getAsString());
                if (r != Rarity.UNKNOWN || "UNKNOWN".equals(x.getAsString())) {
                    rarities.add(r);
                }
            }
        } catch (RuntimeException ignored) {
            rarities.clear();
        }
        try {
            for (JsonElement x : o.getAsJsonArray("expanded")) {
                String k = x.getAsString();
                if (k.length() <= 100 && expanded.size() < MAX_EXPANDED) {
                    expanded.add(k);
                }
            }
        } catch (RuntimeException ignored) {
            expanded.clear();
        }
        page = 0;
        invalidate();
    }
}
