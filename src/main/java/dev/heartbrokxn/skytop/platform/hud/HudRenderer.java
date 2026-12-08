package dev.heartbrokxn.skytop.platform.hud;

import dev.heartbrokxn.skytop.core.hud.HudElementSpec;
import dev.heartbrokxn.skytop.core.hud.HudElementState;
import dev.heartbrokxn.skytop.core.hud.HudGeometry;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/** Draws one HUD element. Shared by the in-game HUD and the HUD editor so both always look identical. */
public final class HudRenderer {

    public static final int PADDING = 3;
    public static final int LINE_GAP = 1;

    /** Where an element ended up on screen (already scaled). */
    public record Box(int x, int y, int width, int height) {
        public boolean contains(double px, double py) {
            return HudGeometry.contains(x, y, width, height, px, py);
        }
    }

    private HudRenderer() {}

    /** Unscaled size of the content box. */
    public static int[] contentSize(Font font, List<String> lines) {
        int w = 0;
        for (String line : lines) {
            w = Math.max(w, font.width(line));
        }
        int h = lines.size() * font.lineHeight + Math.max(0, lines.size() - 1) * LINE_GAP;
        return new int[] {w + PADDING * 2, h + PADDING * 2};
    }

    public static Box layout(Font font, HudElementState state, List<String> lines, int screenW, int screenH) {
        int[] content = contentSize(font, lines);
        int scaledW = Math.round(content[0] * state.scale());
        int scaledH = Math.round(content[1] * state.scale());
        int[] pos = HudGeometry.position(state, screenW, screenH, scaledW, scaledH);
        return new Box(pos[0], pos[1], scaledW, scaledH);
    }

    public static Box draw(GuiGraphicsExtractor g, Font font, HudElementSpec spec, HudElementState state,
                           List<String> lines, int screenW, int screenH) {
        Box box = layout(font, state, lines, screenW, screenH);
        int[] content = contentSize(font, lines);
        g.pose().pushMatrix();
        try {
            g.pose().translate((float) box.x(), (float) box.y());
            g.pose().scale(state.scale());
            if (state.backgroundOpacity() > 0) {
                g.fill(0, 0, content[0], content[1], state.effectiveBackgroundColor());
            }
            int color = state.effectiveTextColor();
            int y = PADDING;
            for (String line : lines) {
                g.text(font, line, PADDING, y, color, state.shadow());
                y += font.lineHeight + LINE_GAP;
            }
        } finally {
            g.pose().popMatrix();
        }
        return box;
    }
}
