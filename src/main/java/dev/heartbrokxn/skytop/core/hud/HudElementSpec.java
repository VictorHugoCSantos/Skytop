package dev.heartbrokxn.skytop.core.hud;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Describes one HUD element that a module contributes: where it starts, what it shows, and when it
 * is available. The renderer only ever calls {@link #lines()} for elements that are active and enabled
 * in the current layout, so inactive modules cost nothing per frame.
 */
public final class HudElementSpec {

    private final String id;
    private final String displayName;
    private final HudElementState defaults;
    private final Supplier<List<String>> lines;
    private final List<String> sampleLines;
    private final BooleanSupplier active;

    public HudElementSpec(String id, String displayName, HudElementState defaults,
                          Supplier<List<String>> lines, List<String> sampleLines, BooleanSupplier active) {
        this.id = id;
        this.displayName = displayName;
        this.defaults = new HudElementState(defaults);
        this.lines = lines;
        this.sampleLines = List.copyOf(sampleLines);
        this.active = active;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public HudElementState defaults() {
        return new HudElementState(defaults);
    }

    /** Current lines. May be empty, in which case the element is not drawn outside the editor. */
    public List<String> lines() {
        List<String> l = lines.get();
        return l == null ? List.of() : l;
    }

    /** Placeholder content shown by the GUI editor when {@link #lines()} is empty. */
    public List<String> sampleLines() {
        return sampleLines;
    }

    /** False when the owning module is disabled. */
    public boolean isActive() {
        return active.getAsBoolean();
    }
}
