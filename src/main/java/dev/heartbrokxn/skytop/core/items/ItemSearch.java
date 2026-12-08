package dev.heartbrokxn.skytop.core.items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Search over a catalog. The text each item is matched against (name and id, lower case, underscores as
 * spaces) is built once, so a search is one pass of plain substring checks, which stays well below a
 * millisecond for the several thousand SkyBlock items.
 * Every word typed must appear in the name or the id. Exact and prefix matches rank first.
 */
public final class ItemSearch {

    private final ItemCatalog catalog;
    private final List<ItemEntry> items;
    private final String[] names;
    private final String[] keys;

    public ItemSearch(ItemCatalog catalog) {
        this.catalog = catalog;
        this.items = catalog.items();
        this.names = new String[items.size()];
        this.keys = new String[items.size()];
        for (int i = 0; i < items.size(); i++) {
            ItemEntry e = items.get(i);
            names[i] = e.name().toLowerCase(Locale.ROOT);
            keys[i] = names[i] + ' ' + e.id().toLowerCase(Locale.ROOT).replace('_', ' ');
        }
    }

    public List<ItemEntry> search(ItemQuery q) {
        String text = q.text().toLowerCase(Locale.ROOT).replace('_', ' ').strip();
        String[] terms = text.isEmpty() ? new String[0] : text.split("\\s+");
        List<ItemEntry> exact = new ArrayList<>();
        List<ItemEntry> prefix = new ArrayList<>();
        List<ItemEntry> rest = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            ItemEntry e = items.get(i);
            if (!q.rarities().isEmpty() && !q.rarities().contains(e.rarity())) {
                continue;
            }
            if (!q.topGroup().isEmpty() && !q.topGroup().equals(catalog.groupOf(e)[0])) {
                continue;
            }
            if (!matches(keys[i], terms)) {
                continue;
            }
            if (terms.length == 0) {
                rest.add(e);
            } else if (names[i].equals(text) || e.id().equalsIgnoreCase(q.text().replace(' ', '_'))) {
                exact.add(e);
            } else if (names[i].startsWith(terms[0])) {
                prefix.add(e);
            } else {
                rest.add(e);
            }
        }
        List<ItemEntry> out = new ArrayList<>(exact.size() + prefix.size() + rest.size());
        out.addAll(exact);
        out.addAll(prefix);
        out.addAll(rest);
        if (q.sort() == ItemQuery.Sort.RARITY && terms.length == 0) {
            out.sort((a, b) -> {
                int c = Integer.compare(b.rarity().ordinal() == Rarity.UNKNOWN.ordinal() ? -1 : b.rarity().ordinal(),
                        a.rarity().ordinal() == Rarity.UNKNOWN.ordinal() ? -1 : a.rarity().ordinal());
                return c != 0 ? c : a.name().compareToIgnoreCase(b.name());
            });
        }
        return out;
    }

    private static boolean matches(String key, String[] terms) {
        for (String t : terms) {
            if (!key.contains(t)) {
                return false;
            }
        }
        return true;
    }
}
