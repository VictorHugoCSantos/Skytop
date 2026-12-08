package dev.heartbrokxn.skytop.core.hud;

import dev.heartbrokxn.skytop.core.util.Text;

/** Converts between an element's stored (anchor, offset) form and absolute screen coordinates. */
public final class HudGeometry {

    private HudGeometry() {}

    /** Absolute top-left corner, clamped so the whole box stays on screen when it fits. */
    public static int[] position(HudElementState s, int screenW, int screenH, int boxW, int boxH) {
        HudAnchor a = s.anchor();
        int x = Math.round(a.fx() * screenW - a.fx() * boxW) + s.offsetX();
        int y = Math.round(a.fy() * screenH - a.fy() * boxH) + s.offsetY();
        return new int[] {clampToScreen(x, boxW, screenW), clampToScreen(y, boxH, screenH)};
    }

    /**
     * Stores an absolute top-left position {@code (x, y)} into {@code s}, choosing the nearest anchor
     * so that the element keeps its place when the window or GUI scale changes.
     */
    public static void place(HudElementState s, int x, int y, int screenW, int screenH, int boxW, int boxH) {
        int cx = clampToScreen(x, boxW, screenW);
        int cy = clampToScreen(y, boxH, screenH);
        HudAnchor a = HudAnchor.nearest(cx + boxW / 2.0, cy + boxH / 2.0, screenW, screenH);
        s.setAnchor(a);
        s.setOffsetX(cx - Math.round(a.fx() * screenW - a.fx() * boxW));
        s.setOffsetY(cy - Math.round(a.fy() * screenH - a.fy() * boxH));
    }

    private static int clampToScreen(int pos, int box, int screen) {
        if (box >= screen) {
            return 0;
        }
        return Text.clamp(pos, 0, screen - box);
    }

    public static boolean contains(int x, int y, int w, int h, double px, double py) {
        return px >= x && px < x + w && py >= y && py < y + h;
    }
}
