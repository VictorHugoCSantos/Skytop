package dev.heartbrokxn.skytop.platform.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.actions.ActionResult;
import dev.heartbrokxn.skytop.core.shortcut.ShortcutManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Custom shortcuts: one key runs one command that you typed. No chains, no delays, no repetition.
 * The command is sent to the server exactly as if you had typed it in chat.
 */
public final class ShortcutScreen extends Screen {

    private static final int PANEL_W = 380;
    private static final int ROW_H = 16;

    private final SkytopCore core;
    private final Screen parent;
    private EditBox nameBox;
    private EditBox commandBox;
    private Button keyButton;
    private boolean capturing;
    private int pendingKey = -1;
    private String message = "";
    private int messageColor = Ui.MUTED;
    private int scroll;

    public ShortcutScreen(SkytopCore core, Screen parent) {
        super(Component.literal("Skytop shortcuts"));
        this.core = core;
        this.parent = parent;
    }

    private int left() {
        return (this.width - PANEL_W) / 2;
    }

    private int listBottom() {
        return this.height - 96;
    }

    @Override
    protected void init() {
        super.init();
        Font f = this.getFont();
        int x = left() + 8;
        int y = this.height - 84;
        nameBox = new EditBox(f, x, y, 90, 18, Component.literal("Name"));
        nameBox.setMaxLength(24);
        nameBox.setHint(Component.literal("name"));
        this.addRenderableWidget(nameBox);
        commandBox = new EditBox(f, x + 94, y, PANEL_W - 16 - 94 - 90, 18, Component.literal("Command"));
        commandBox.setMaxLength(ShortcutManager.MAX_COMMAND_LENGTH);
        commandBox.setHint(Component.literal("command, e.g. warp hub"));
        this.addRenderableWidget(commandBox);
        keyButton = Button.builder(Component.literal("Set key"), b -> {
            capturing = true;
            message = "Press the key you want (Esc cancels).";
            messageColor = Ui.ACCENT;
            updateKeyButton();
        }).bounds(left() + PANEL_W - 8 - 86, y - 1, 86, 20).build();
        this.addRenderableWidget(keyButton);
        this.addRenderableWidget(Button.builder(Component.literal("Add shortcut"), b -> add())
                .bounds(x, y + 24, 100, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Back"), b -> this.onClose())
                .bounds(left() + PANEL_W - 8 - 60, y + 24, 60, 20).build());
    }

    private void updateKeyButton() {
        String text = capturing ? "Press a key..." : (pendingKey > 0 ? keyName(pendingKey) : "Set key");
        keyButton.setMessage(Component.literal(text));
    }

    static String keyName(int code) {
        try {
            return InputConstants.Type.KEYSYM.getOrCreate(code).getDisplayName().getString();
        } catch (RuntimeException e) {
            return ShortcutManager.keyLabel(code);
        }
    }

    private void add() {
        ActionResult result = core.actions().shortcutAdd(nameBox.getValue(), commandBox.getValue(), pendingKey);
        if (!result.ok()) {
            message = result.message();
            messageColor = Ui.BAD;
            return;
        }
        nameBox.setValue("");
        commandBox.setValue("");
        pendingKey = -1;
        updateKeyButton();
        message = "Shortcut added.";
        messageColor = Ui.GOOD;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // Drawn in extractRenderState; see MenuScreen for the reason.
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        Font f = this.getFont();
        g.fill(0, 0, this.width, this.height, Ui.DIM);
        Ui.panel(g, left(), 12, PANEL_W, this.height - 24);
        g.text(f, "Shortcuts", left() + 8, 20, Ui.ACCENT, true);
        g.text(f, "One key = one command you typed yourself. Max "
                + ShortcutManager.MAX_SHORTCUTS + ". Cooldown " + ShortcutManager.COOLDOWN_MS / 1000 + "s.",
                left() + 8, 32, Ui.MUTED, false);
        List<ShortcutManager.Shortcut> list = core.shortcuts().all();
        int top = 48;
        g.enableScissor(left() + 4, top, left() + PANEL_W - 4, listBottom());
        try {
            if (list.isEmpty()) {
                g.text(f, "No shortcuts yet. Fill in the fields below, pick a key and press Add.",
                        left() + 8, top + 4, Ui.MUTED, false);
            }
            int y = top - scroll;
            for (ShortcutManager.Shortcut s : list) {
                boolean hover = Ui.inside(mouseX, mouseY, left() + 4, y, PANEL_W - 8, ROW_H);
                if (hover) {
                    g.fill(left() + 4, y, left() + PANEL_W - 4, y + ROW_H, Ui.HOVER);
                }
                g.text(f, s.label(), left() + 10, y + 4, Ui.TEXT, false);
                g.text(f, "[" + keyName(s.keyCode()) + "]", left() + 90, y + 4, Ui.ACCENT, false);
                g.text(f, "/" + s.command(), left() + 150, y + 4, Ui.MUTED, false);
                g.text(f, "remove", left() + PANEL_W - 10 - f.width("remove"), y + 4, Ui.BAD, false);
                y += ROW_H;
            }
        } finally {
            g.disableScissor();
        }
        if (!message.isEmpty()) {
            g.text(f, message, left() + 8, this.height - 100 + 4, messageColor, false);
        }
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        int y = 48 - scroll;
        for (ShortcutManager.Shortcut s : core.shortcuts().all()) {
            boolean onRemove = event.x() >= left() + PANEL_W - 60 && event.x() < left() + PANEL_W - 4
                    && event.y() >= y && event.y() < y + ROW_H && event.y() < listBottom();
            if (onRemove) {
                ActionResult removed = core.actions().shortcutRemove(s.label());
                message = removed.ok() ? "Removed '" + s.label() + "'." : removed.message();
                messageColor = removed.ok() ? Ui.MUTED : Ui.BAD;
                return true;
            }
            y += ROW_H;
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (capturing) {
            if (event.isEscape()) {
                capturing = false;
                message = "";
            } else {
                pendingKey = event.key();
                capturing = false;
                message = "Key set: " + keyName(pendingKey);
                messageColor = Ui.GOOD;
            }
            updateKeyButton();
            return true;
        }
        if ((nameBox.isFocused() || commandBox.isFocused()) && !event.isEscape()) {
            if (event.isConfirmation()) {
                add();
                return true;
            }
            if (nameBox.isFocused() && nameBox.keyPressed(event)) {
                return true;
            }
            if (commandBox.isFocused() && commandBox.keyPressed(event)) {
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (nameBox.isFocused() && nameBox.charTyped(event)) {
            return true;
        }
        if (commandBox.isFocused() && commandBox.charTyped(event)) {
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int max = Math.max(0, core.shortcuts().all().size() * ROW_H - (listBottom() - 48));
        scroll = Math.max(0, Math.min(scroll + (int) Math.round(-scrollY * 14), max));
        return true;
    }

    @Override
    public void onClose() {
        core.saveNow();
        Minecraft.getInstance().setScreenAndShow(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
