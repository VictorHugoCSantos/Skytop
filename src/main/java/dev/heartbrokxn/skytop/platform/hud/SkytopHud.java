package dev.heartbrokxn.skytop.platform.hud;

import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.hud.HudElementSpec;
import dev.heartbrokxn.skytop.core.hud.HudElementState;
import dev.heartbrokxn.skytop.core.log.Log;
import dev.heartbrokxn.skytop.core.notify.NotificationCenter;
import dev.heartbrokxn.skytop.platform.screen.HudEditorScreen;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Registers the Skytop HUD layer: every enabled element of the active layout, then the notification pop-ups. */
public final class SkytopHud implements HudElement {

    private final SkytopCore core;
    private final Set<String> reportedFaults = new HashSet<>();

    public SkytopHud(SkytopCore core) {
        this.core = core;
    }

    public void register() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("skytop", "hud"), this);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        Font font = mc.font;
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        // The HUD editor draws the elements itself so that they can be dragged.
        if (!(mc.gui.screen() instanceof HudEditorScreen) && core.core().hudVisible.on()) {
            for (HudElementSpec spec : core.layouts().specs()) {
                drawElement(graphics, font, spec, w, h);
            }
        }
        drawNotifications(graphics, font, w);
    }

    private void drawElement(GuiGraphicsExtractor g, Font font, HudElementSpec spec, int w, int h) {
        try {
            if (!spec.isActive()) {
                return;
            }
            HudElementState state = core.layouts().state(spec.id());
            if (!state.isEnabled()) {
                return;
            }
            List<String> lines = spec.lines();
            if (lines.isEmpty()) {
                return;
            }
            HudRenderer.draw(g, font, spec, state, lines, w, h);
        } catch (RuntimeException e) {
            if (reportedFaults.add(spec.id())) {
                Log.error("HUD element '" + spec.id() + "' failed to draw", e);
            }
        }
    }

    private void drawNotifications(GuiGraphicsExtractor g, Font font, int screenW) {
        List<NotificationCenter.Notification> list = core.notifications().visible();
        int y = 6;
        int maxWidth = Math.min(260, screenW - 16);
        for (NotificationCenter.Notification n : list) {
            String title = fit(font, n.title(), maxWidth - 12);
            String message = fit(font, n.message(), maxWidth - 12);
            int width = Math.max(font.width(title), font.width(message)) + 12;
            int x = (screenW - width) / 2;
            int height = font.lineHeight * 2 + 10;
            int accent = switch (n.level()) {
                case INFO -> 0xFF55AAFF;
                case SUCCESS -> 0xFF55FF55;
                case WARNING -> 0xFFFFAA00;
                case ERROR -> 0xFFFF5555;
            };
            g.fill(x, y, x + width, y + height, 0xCC101010);
            g.fill(x, y, x + 2, y + height, accent);
            g.text(font, title, x + 6, y + 4, accent, true);
            g.text(font, message, x + 6, y + 5 + font.lineHeight, 0xFFFFFFFF, true);
            y += height + 4;
        }
    }

    static String fit(Font font, String text, int maxWidth) {
        if (font.width(text) <= maxWidth) {
            return text;
        }
        String s = text;
        while (s.length() > 1 && font.width(s + "...") > maxWidth) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "...";
    }
}
