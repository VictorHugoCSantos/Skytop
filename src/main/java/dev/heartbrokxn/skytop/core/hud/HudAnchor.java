package dev.heartbrokxn.skytop.core.hud;

/**
 * The point of the screen an element is attached to. The element is attached by the same point of
 * its own box, so a {@code BOTTOM_RIGHT} element grows towards the top-left and never leaves the screen.
 */
public enum HudAnchor {
    TOP_LEFT(0f, 0f),
    TOP_CENTER(0.5f, 0f),
    TOP_RIGHT(1f, 0f),
    MIDDLE_LEFT(0f, 0.5f),
    CENTER(0.5f, 0.5f),
    MIDDLE_RIGHT(1f, 0.5f),
    BOTTOM_LEFT(0f, 1f),
    BOTTOM_CENTER(0.5f, 1f),
    BOTTOM_RIGHT(1f, 1f);

    private final float fx;
    private final float fy;

    HudAnchor(float fx, float fy) {
        this.fx = fx;
        this.fy = fy;
    }

    public float fx() {
        return fx;
    }

    public float fy() {
        return fy;
    }

    /** The anchor whose region of a 3x3 grid contains the point {@code (cx, cy)}. */
    public static HudAnchor nearest(double cx, double cy, int screenW, int screenH) {
        int col = cx < screenW / 3.0 ? 0 : (cx < screenW * 2 / 3.0 ? 1 : 2);
        int row = cy < screenH / 3.0 ? 0 : (cy < screenH * 2 / 3.0 ? 1 : 2);
        return values()[row * 3 + col];
    }

    public static HudAnchor parse(String name, HudAnchor fallback) {
        if (name == null) {
            return fallback;
        }
        try {
            return valueOf(name.strip().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
