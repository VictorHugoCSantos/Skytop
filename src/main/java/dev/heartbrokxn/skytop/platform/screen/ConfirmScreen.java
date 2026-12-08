package dev.heartbrokxn.skytop.platform.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * "Are you sure?" dialog for destructive operations. Enter does not confirm on purpose: only a click on the
 * red button does, and Esc or Cancel return to the previous screen without doing anything.
 */
final class ConfirmScreen extends Screen {

    private static final int W = 300;

    private final Screen back;
    private final String question;
    private final String detail;
    private final String yesLabel;
    private final Runnable onYes;

    ConfirmScreen(Screen back, String question, String detail, String yesLabel, Runnable onYes) {
        super(Component.literal("Confirm"));
        this.back = back;
        this.question = question;
        this.detail = detail;
        this.yesLabel = yesLabel;
        this.onYes = onYes;
    }

    private List<String> detailLines() {
        return ItemBrowserScreen.wrap(this.getFont(), detail, W - 24);
    }

    private int panelH() {
        return 62 + detailLines().size() * 10;
    }

    private int left() {
        return (this.width - W) / 2;
    }

    private int top() {
        return Math.max(10, (this.height - panelH()) / 2);
    }

    @Override
    protected void init() {
        super.init();
        int y = top() + panelH() - 28;
        int bw = (W - 24 - 6) / 2;
        this.addRenderableWidget(Button.builder(Component.literal(yesLabel), b -> {
            Minecraft.getInstance().setScreenAndShow(back);
            onYes.run();
        }).bounds(left() + 12, y, bw, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> this.onClose())
                .bounds(left() + 12 + bw + 6, y, bw, 20).build());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // drawn in extractRenderState
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        Font f = this.getFont();
        g.fill(0, 0, this.width, this.height, Ui.DIM);
        Ui.panel(g, left(), top(), W, panelH());
        g.text(f, question, left() + 12, top() + 12, Ui.BAD, true);
        int y = top() + 28;
        for (String line : detailLines()) {
            g.text(f, line, left() + 12, y, Ui.MUTED, false);
            y += 10;
        }
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreenAndShow(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
