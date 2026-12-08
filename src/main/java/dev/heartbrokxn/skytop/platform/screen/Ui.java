package dev.heartbrokxn.skytop.platform.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Colors and tiny drawing helpers shared by the Skytop screens. */
final class Ui {

    static final int DIM = 0x99080810;
    static final int PANEL = 0xF2131420;
    static final int PANEL_LIGHT = 0xF21C1E2E;
    static final int BORDER = 0xFF2E3048;
    static final int ACCENT = 0xFFFF9F5A;
    static final int TEXT = 0xFFFFFFFF;
    static final int MUTED = 0xFFAAAAAA;
    static final int GOOD = 0xFF5FE3A1;
    static final int BAD = 0xFFFF6B7A;
    static final int HOVER = 0x24FFFFFF;
    static final int SELECTED = 0x40FF9F5A;

    private Ui() {}

    /** Rounded panel: soft border, dark body and a thin ember accent line under the top edge. */
    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        roundRect(g, x, y, w, h, 5, BORDER);
        roundRect(g, x + 1, y + 1, w - 2, h - 2, 4, PANEL);
        for (int i = 0; i < w - 20; i++) {
            float t = i / (float) Math.max(1, w - 21);
            g.fill(x + 10 + i, y + 1, x + 11 + i, y + 2, mix(0xFFFF7A59, 0xFFFFC857, t));
        }
    }

    /** Filled rounded rectangle built from plain fills (no textures, works on any GUI scale). */
    static void roundRect(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int rad = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        for (int i = 0; i < rad; i++) {
            double dy = rad - i - 0.5;
            int inset = rad - (int) Math.floor(Math.sqrt(Math.max(0.0, rad * (double) rad - dy * dy)));
            g.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            g.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, color);
        }
        if (h - 2 * rad > 0) {
            g.fill(x, y + rad, x + w, y + h - rad, color);
        }
    }

    /** On/off pill with a round knob. */
    static void pill(GuiGraphicsExtractor g, int x, int y, boolean on) {
        roundRect(g, x, y, 26, 12, 6, on ? 0xFF2F9E6B : 0xFF4A4D63);
        int kx = on ? x + 15 : x + 1;
        roundRect(g, kx, y + 1, 10, 10, 5, 0xFFF4F4FA);
    }

    static int mix(int a, int b, float t) {
        int ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255;
        int br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
        return 0xFF000000 | ((int) (ar + (br - ar) * t) << 16) | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }

    static void border(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    static boolean inside(double px, double py, int x, int y, int w, int h) {
        return px >= x && px < x + w && py >= y && py < y + h;
    }

    /** {@code s} cut to fit {@code maxWidth} pixels, with "..." when something was removed. */
    static String trim(net.minecraft.client.gui.Font f, String s, int maxWidth) {
        if (f.width(s) <= maxWidth) {
            return s;
        }
        String t = s;
        while (t.length() > 1 && f.width(t + "...") > maxWidth) {
            t = t.substring(0, t.length() - 1);
        }
        return t + "...";
    }

    /** Small tooltip box with lines of text, kept inside the screen. */
    static void tooltip(GuiGraphicsExtractor g, net.minecraft.client.gui.Font f, java.util.List<String> lines,
                        int mouseX, int mouseY, int screenW, int screenH) {
        if (lines.isEmpty()) {
            return;
        }
        int w = 0;
        for (String l : lines) {
            w = Math.max(w, f.width(l));
        }
        int h = lines.size() * 10 + 6;
        int x = Math.min(mouseX + 10, screenW - w - 10);
        int y = Math.min(mouseY - 4, screenH - h - 2);
        x = Math.max(2, x);
        y = Math.max(2, y);
        roundRect(g, x - 1, y - 1, w + 10, h + 2, 4, ACCENT);
        roundRect(g, x, y, w + 8, h, 3, 0xF0101018);
        for (int i = 0; i < lines.size(); i++) {
            g.text(f, lines.get(i), x + 4, y + 4 + i * 10, i == 0 ? TEXT : MUTED, false);
        }
    }

    /** Chip with a label; the filled variant marks an active filter. */
    static void chip(GuiGraphicsExtractor g, net.minecraft.client.gui.Font f, String label, int x, int y, int w, boolean active, boolean hover) {
        roundRect(g, x, y, w, 12, 5, active ? 0xFF3A6F57 : hover ? 0xFF3A3D55 : 0xFF2A2C40);
        g.text(f, label, x + (w - f.width(label)) / 2, y + 2, active ? TEXT : MUTED, false);
    }

    /** Colour of a rarity as ARGB. */
    static int rarityColor(dev.heartbrokxn.skytop.core.items.Rarity r) {
        return switch (r) {
            case COMMON -> 0xFFFFFFFF;
            case UNCOMMON -> 0xFF55FF55;
            case RARE -> 0xFF5555FF;
            case EPIC -> 0xFFAA00AA;
            case LEGENDARY -> 0xFFFFAA00;
            case MYTHIC -> 0xFFFF55FF;
            case SPECIAL -> 0xFFFF5555;
            case UNKNOWN -> 0xFFAAAAAA;
        };
    }
}
