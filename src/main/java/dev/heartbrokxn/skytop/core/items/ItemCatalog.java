package dev.heartbrokxn.skytop.core.items;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/** An immutable, deduplicated set of items with lookup, validation and grouping. */
public final class ItemCatalog {

    /** Result of checking an item reference typed by the user or found in a setting. */
    public record Validation(Status status, String normalizedId, List<String> suggestions) {
        public enum Status { VALID, UNKNOWN, INVALID_FORMAT }

        public boolean valid() {
            return status == Status.VALID;
        }
    }

    private static final ItemCatalog EMPTY = new ItemCatalog(List.of(), List.of(), 0, 0);

    private final List<ItemEntry> items;
    private final Map<String, ItemEntry> byId;
    private final Map<String, String[]> groups;
    private final List<String> duplicateIds;
    private final int invalidCount;
    private final long lastUpdated;
    private final Map<Rarity, Integer> rarityCounts = new java.util.EnumMap<>(Rarity.class);

    ItemCatalog(List<ItemEntry> unique, List<String> duplicateIds, int invalidCount, long lastUpdated) {
        List<ItemEntry> sorted = new ArrayList<>(unique);
        sorted.sort((a, b) -> {
            int c = a.name().compareToIgnoreCase(b.name());
            return c != 0 ? c : a.id().compareTo(b.id());
        });
        this.items = Collections.unmodifiableList(sorted);
        Map<String, ItemEntry> map = new HashMap<>();
        for (ItemEntry e : sorted) {
            map.put(e.id(), e);
            rarityCounts.merge(e.rarity(), 1, Integer::sum);
        }
        this.byId = Collections.unmodifiableMap(map);
        this.groups = Collections.unmodifiableMap(ItemGrouping.assign(sorted));
        this.duplicateIds = List.copyOf(duplicateIds);
        this.invalidCount = invalidCount;
        this.lastUpdated = lastUpdated;
    }

    public static ItemCatalog empty() {
        return EMPTY;
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    public int size() {
        return items.size();
    }

    /** All items sorted by name (ignoring case), then id. */
    public List<ItemEntry> items() {
        return items;
    }

    public Optional<ItemEntry> find(String id) {
        return id == null ? Optional.empty() : Optional.ofNullable(byId.get(normalizeId(id)));
    }

    /** Two-level path {@code [parent, child]} that the item belongs to. */
    public String[] groupOf(ItemEntry item) {
        String[] g = groups.get(item.id());
        return g == null ? new String[] {"Other", "Other"} : g.clone();
    }

    public List<String> duplicateIds() {
        return duplicateIds;
    }

    /** Entries in the source that were skipped because they were malformed. */
    public int invalidCount() {
        return invalidCount;
    }

    public long lastUpdated() {
        return lastUpdated;
    }

    public int count(Rarity rarity) {
        return rarityCounts.getOrDefault(rarity, 0);
    }

    public Set<String> categories() {
        Set<String> out = new TreeSet<>();
        for (ItemEntry e : items) {
            if (e.hasCategory()) {
                out.add(e.category());
            }
        }
        return out;
    }

    public static String normalizeId(String raw) {
        return raw.strip().toUpperCase(Locale.ROOT).replace(' ', '_');
    }

    /** Checks a reference. Unknown references come with up to three close matches. */
    public Validation validate(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > 100) {
            return new Validation(Validation.Status.INVALID_FORMAT, "", List.of());
        }
        String id = normalizeId(raw);
        if (!ItemCatalogParser.ID_PATTERN.matcher(id).matches()) {
            return new Validation(Validation.Status.INVALID_FORMAT, id, List.of());
        }
        if (byId.containsKey(id)) {
            return new Validation(Validation.Status.VALID, id, List.of());
        }
        return new Validation(Validation.Status.UNKNOWN, id, suggest(id, 3));
    }

    List<String> suggest(String id, int limit) {
        Set<String> out = new LinkedHashSet<>();
        for (ItemEntry e : items) {
            if (e.id().startsWith(id) || (id.length() >= 4 && e.id().contains(id))) {
                out.add(e.id());
                if (out.size() >= limit) {
                    return new ArrayList<>(out);
                }
            }
        }
        int maxDistance = Math.max(2, id.length() / 5);
        List<String[]> scored = new ArrayList<>();
        for (ItemEntry e : items) {
            if (Math.abs(e.id().length() - id.length()) > maxDistance) {
                continue;
            }
            int d = distance(id, e.id(), maxDistance);
            if (d <= maxDistance) {
                scored.add(new String[] {String.valueOf(d), e.id()});
            }
        }
        scored.sort((a, b) -> {
            int c = Integer.compare(Integer.parseInt(a[0]), Integer.parseInt(b[0]));
            return c != 0 ? c : a[1].compareTo(b[1]);
        });
        for (String[] s : scored) {
            out.add(s[1]);
            if (out.size() >= limit) {
                break;
            }
        }
        return new ArrayList<>(out);
    }

    /** Levenshtein distance that gives up (returns {@code limit + 1}) once it exceeds {@code limit}. */
    static int distance(String a, String b, int limit) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            int rowMin = cur[0];
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
                rowMin = Math.min(rowMin, cur[j]);
            }
            if (rowMin > limit) {
                return limit + 1;
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }
}
