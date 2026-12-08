package dev.heartbrokxn.skytop.core.hud;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.heartbrokxn.skytop.core.log.Log;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Owns all HUD layouts and the registry of HUD elements contributed by modules.
 * Layouts are created lazily: an element that a layout has never seen starts from its defaults.
 */
public final class LayoutManager {

    public static final String DEFAULT_LAYOUT = "default";
    public static final int MAX_LAYOUTS = 16;
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9 _-]{0,23}");

    private final Map<String, HudElementSpec> specs = new LinkedHashMap<>();
    private final Map<String, HudLayout> layouts = new LinkedHashMap<>();
    private String activeName = DEFAULT_LAYOUT;
    private Runnable changeListener = () -> { };

    public LayoutManager() {
        layouts.put(DEFAULT_LAYOUT, new HudLayout(DEFAULT_LAYOUT));
    }

    public void setChangeListener(Runnable listener) {
        this.changeListener = listener == null ? () -> { } : listener;
    }

    /** Call after any user-visible change so that the configuration gets saved. */
    public void changed() {
        changeListener.run();
    }

    // ---- element registry ----

    public void register(HudElementSpec spec) {
        specs.put(spec.id(), spec);
    }

    public List<HudElementSpec> specs() {
        return List.copyOf(specs.values());
    }

    public Optional<HudElementSpec> spec(String id) {
        return Optional.ofNullable(specs.get(id));
    }

    // ---- layouts ----

    public HudLayout active() {
        return layouts.get(activeName);
    }

    public String activeName() {
        return activeName;
    }

    public List<String> layoutNames() {
        return List.copyOf(layouts.keySet());
    }

    /** The state of {@code id} in the active layout, created from defaults on first use. */
    public HudElementState state(String id) {
        return stateIn(active(), id);
    }

    private HudElementState stateIn(HudLayout layout, String id) {
        HudElementState s = layout.get(id);
        if (s == null) {
            HudElementSpec spec = specs.get(id);
            s = spec == null ? new HudElementState() : spec.defaults();
            layout.put(id, s);
        }
        return s;
    }

    public static boolean isValidName(String name) {
        return name != null && NAME.matcher(name).matches();
    }

    /** Creates a new layout as a copy of the active one. Returns an error message or {@code null}. */
    public String create(String name) {
        if (!isValidName(name)) {
            return "Layout names use letters, digits, spaces, '_' and '-' (1-24 characters).";
        }
        if (findName(name) != null) {
            return "A layout named '" + name + "' already exists.";
        }
        if (layouts.size() >= MAX_LAYOUTS) {
            return "Too many layouts (maximum " + MAX_LAYOUTS + ").";
        }
        layouts.put(name, active().copy(name));
        activeName = name;
        changed();
        return null;
    }

    public String switchTo(String name) {
        String actual = findName(name);
        if (actual == null) {
            return "No layout named '" + name + "'.";
        }
        activeName = actual;
        changed();
        return null;
    }

    public String delete(String name) {
        String actual = findName(name);
        if (actual == null) {
            return "No layout named '" + name + "'.";
        }
        if (layouts.size() <= 1) {
            return "You cannot delete the last layout.";
        }
        layouts.remove(actual);
        if (activeName.equals(actual)) {
            activeName = layouts.keySet().iterator().next();
        }
        changed();
        return null;
    }

    /**
     * Renames a layout and keeps its position in the list, its contents and whether it is the active one.
     * Returns an error message or {@code null}. Changing only the letter case of a name is allowed.
     */
    public String rename(String oldName, String newName) {
        String actual = findName(oldName);
        if (actual == null) {
            return "No layout named '" + oldName + "'.";
        }
        String wanted = newName == null ? "" : newName.strip();
        if (!isValidName(wanted)) {
            return "Layout names use letters, digits, spaces, '_' and '-' (1-24 characters).";
        }
        String clash = findName(wanted);
        if (clash != null && !clash.equals(actual)) {
            return "A layout named '" + wanted + "' already exists.";
        }
        if (actual.equals(wanted)) {
            return null;
        }
        Map<String, HudLayout> rebuilt = new LinkedHashMap<>();
        for (Map.Entry<String, HudLayout> e : layouts.entrySet()) {
            if (e.getKey().equals(actual)) {
                rebuilt.put(wanted, e.getValue().copy(wanted));
            } else {
                rebuilt.put(e.getKey(), e.getValue());
            }
        }
        layouts.clear();
        layouts.putAll(rebuilt);
        if (activeName.equals(actual)) {
            activeName = wanted;
        }
        changed();
        return null;
    }

    private String findName(String name) {
        if (name == null) {
            return null;
        }
        for (String n : layouts.keySet()) {
            if (n.equalsIgnoreCase(name.strip())) {
                return n;
            }
        }
        return null;
    }

    public void resetElement(String id) {
        HudElementSpec spec = specs.get(id);
        if (spec != null) {
            active().put(id, spec.defaults());
            changed();
        }
    }

    /** Resets every element of the active layout to its defaults. */
    public void resetActiveLayout() {
        HudLayout layout = active();
        for (HudElementSpec spec : specs.values()) {
            layout.put(spec.id(), spec.defaults());
        }
        changed();
    }

    /** Back to a single pristine default layout. */
    public void resetAll() {
        layouts.clear();
        layouts.put(DEFAULT_LAYOUT, new HudLayout(DEFAULT_LAYOUT));
        activeName = DEFAULT_LAYOUT;
        for (HudElementSpec spec : specs.values()) {
            layouts.get(DEFAULT_LAYOUT).put(spec.id(), spec.defaults());
        }
        changed();
    }

    // ---- persistence ----

    public JsonObject toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("active", activeName);
        JsonObject all = new JsonObject();
        for (HudLayout layout : layouts.values()) {
            JsonObject elements = new JsonObject();
            for (Map.Entry<String, HudElementState> e : layout.states().entrySet()) {
                elements.add(e.getKey(), e.getValue().toJson());
            }
            all.add(layout.name(), elements);
        }
        root.add("layouts", all);
        return root;
    }

    /** Loads layouts, ignoring anything invalid. Always leaves at least the default layout. */
    public void fromJson(JsonElement element) {
        layouts.clear();
        String wanted = DEFAULT_LAYOUT;
        if (element != null && element.isJsonObject()) {
            JsonObject root = element.getAsJsonObject();
            if (root.has("active") && root.get("active").isJsonPrimitive()) {
                wanted = root.get("active").getAsString();
            }
            if (root.has("layouts") && root.get("layouts").isJsonObject()) {
                for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("layouts").entrySet()) {
                    if (!isValidName(entry.getKey()) || layouts.size() >= MAX_LAYOUTS
                            || !entry.getValue().isJsonObject()) {
                        Log.warn("Ignoring invalid HUD layout entry");
                        continue;
                    }
                    HudLayout layout = new HudLayout(entry.getKey());
                    for (Map.Entry<String, JsonElement> e : entry.getValue().getAsJsonObject().entrySet()) {
                        HudElementSpec spec = specs.get(e.getKey());
                        HudElementState defaults = spec == null ? new HudElementState() : spec.defaults();
                        layout.put(e.getKey(), HudElementState.fromJson(e.getValue(), defaults));
                    }
                    layouts.put(entry.getKey(), layout);
                }
            }
        }
        if (layouts.isEmpty()) {
            layouts.put(DEFAULT_LAYOUT, new HudLayout(DEFAULT_LAYOUT));
        }
        String actual = findName(wanted);
        activeName = actual != null ? actual : layouts.keySet().iterator().next();
    }

    public List<String> describe() {
        List<String> out = new ArrayList<>();
        for (String n : layouts.keySet()) {
            out.add(n.equals(activeName) ? n + " (active)" : n);
        }
        return Collections.unmodifiableList(out);
    }
}
