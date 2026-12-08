package dev.heartbrokxn.skytop.core.items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Two-level hierarchy (parent group, child group) over a list of items, with item counts and
 * expand/collapse state kept outside the tree as a set of node keys. {@link #rows(Set)} flattens whatever is
 * currently visible into a list that the interface can draw a slice of, so thousands of collapsed items cost nothing.
 */
public final class CategoryTree {

    /** A group. {@code key} is {@code Parent} or {@code Parent/Child} and is what expand state refers to. */
    public static final class Node {
        private final String key;
        private final String label;
        private final int depth;
        private final List<Node> children = new ArrayList<>();
        private final List<ItemEntry> items = new ArrayList<>();
        private int count;

        Node(String key, String label, int depth) {
            this.key = key;
            this.label = label;
            this.depth = depth;
        }

        public String key() {
            return key;
        }

        public String label() {
            return label;
        }

        public int depth() {
            return depth;
        }

        /** Items in this group including all sub-groups. */
        public int count() {
            return count;
        }

        public List<Node> children() {
            return children;
        }

        public List<ItemEntry> items() {
            return items;
        }
    }

    /** One visible line: either a group header or an item. */
    public record Row(Node node, ItemEntry item, int depth, boolean expanded) {
        public boolean isItem() {
            return item != null;
        }
    }

    private final List<Node> roots;

    private CategoryTree(List<Node> roots) {
        this.roots = roots;
    }

    public static CategoryTree build(List<ItemEntry> items, ItemCatalog catalog) {
        Map<String, Node> tops = new LinkedHashMap<>();
        Map<String, Node> subs = new LinkedHashMap<>();
        for (ItemEntry e : items) {
            String[] g = catalog.groupOf(e);
            Node top = tops.computeIfAbsent(g[0], k -> new Node(k, k, 0));
            String subKey = g[0] + "/" + g[1];
            Node sub = subs.get(subKey);
            if (sub == null) {
                sub = new Node(subKey, g[1], 1);
                subs.put(subKey, sub);
                top.children.add(sub);
            }
            sub.items.add(e);
            sub.count++;
            top.count++;
        }
        List<Node> roots = new ArrayList<>(tops.values());
        roots.sort((a, b) -> {
            int c = Integer.compare(ItemGrouping.topRank(a.label), ItemGrouping.topRank(b.label));
            return c != 0 ? c : a.label.compareToIgnoreCase(b.label);
        });
        for (Node r : roots) {
            r.children.sort((a, b) -> a.label.compareToIgnoreCase(b.label));
        }
        return new CategoryTree(roots);
    }

    public List<Node> roots() {
        return roots;
    }

    public int totalItems() {
        int n = 0;
        for (Node r : roots) {
            n += r.count;
        }
        return n;
    }

    /** Flattens the visible part of the tree. Item rows only exist under expanded child groups. */
    public List<Row> rows(Set<String> expanded) {
        List<Row> out = new ArrayList<>();
        for (Node top : roots) {
            boolean topOpen = expanded.contains(top.key);
            out.add(new Row(top, null, 0, topOpen));
            if (!topOpen) {
                continue;
            }
            for (Node sub : top.children) {
                boolean subOpen = expanded.contains(sub.key);
                out.add(new Row(sub, null, 1, subOpen));
                if (subOpen) {
                    for (ItemEntry e : sub.items) {
                        out.add(new Row(sub, e, 2, false));
                    }
                }
            }
        }
        return out;
    }

    /** Keys of every group, used for "expand all". */
    public List<String> allKeys() {
        List<String> keys = new ArrayList<>();
        for (Node top : roots) {
            keys.add(top.key);
            for (Node sub : top.children) {
                keys.add(sub.key);
            }
        }
        return keys;
    }
}
