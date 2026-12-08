package dev.heartbrokxn.skytop.core.hud;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** A named set of element states. */
public final class HudLayout {

    private final String name;
    private final Map<String, HudElementState> states = new LinkedHashMap<>();

    public HudLayout(String name) {
        this.name = name;
    }

    public String name() {
        return name;
    }

    public Map<String, HudElementState> states() {
        return Collections.unmodifiableMap(states);
    }

    public HudElementState get(String id) {
        return states.get(id);
    }

    public void put(String id, HudElementState state) {
        states.put(id, state);
    }

    public HudLayout copy(String newName) {
        HudLayout c = new HudLayout(newName);
        for (Map.Entry<String, HudElementState> e : states.entrySet()) {
            c.states.put(e.getKey(), new HudElementState(e.getValue()));
        }
        return c;
    }
}
