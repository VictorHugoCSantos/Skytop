package dev.heartbrokxn.skytop.platform;

import com.mojang.blaze3d.platform.InputConstants;
import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.event.Events;
import dev.heartbrokxn.skytop.core.log.Log;
import dev.heartbrokxn.skytop.core.shortcut.ShortcutManager;
import dev.heartbrokxn.skytop.core.util.Text;
import dev.heartbrokxn.skytop.platform.command.SkytopCommands;
import dev.heartbrokxn.skytop.platform.hud.SkytopHud;
import dev.heartbrokxn.skytop.platform.screen.HomeScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Fabric client entry point: wires the platform-independent core into the game. */
public final class SkytopClient implements ClientModInitializer {

    private static final Logger LOGGER = LoggerFactory.getLogger("Skytop");
    /** GLFW_KEY_RIGHT_SHIFT. */
    private static final int DEFAULT_MENU_KEY = 344;

    private static volatile Supplier<Screen> pendingScreen;

    private SkytopCore core;
    private KeyMapping menuKey;
    private final Map<Integer, Boolean> keyWasDown = new HashMap<>();

    /**
     * Opens a screen on the next client tick. Needed because a command runs while the chat screen is
     * still open, and the chat screen closes itself right after the command, which would close ours too.
     */
    public static void openScreenNextTick(Supplier<Screen> screen) {
        pendingScreen = screen;
    }

    @Override
    public void onInitializeClient() {
        Log.setSink((level, message, error) -> {
            switch (level) {
                case DEBUG -> LOGGER.debug(message);
                case INFO -> LOGGER.info(message);
                case WARN -> {
                    if (error == null) {
                        LOGGER.warn(message);
                    } else {
                        LOGGER.warn(message, error);
                    }
                }
                case ERROR -> LOGGER.error(message, error);
            }
        });
        Path dir = FabricLoader.getInstance().getConfigDir().resolve("skytop");
        core = new SkytopCore(new McPlatform(), dir);
        core.start();
        if (!core.lastLoadNote().isEmpty()) {
            core.notifications().warn("Skytop", core.lastLoadNote());
        }

        new SkytopHud(core).register();
        registerKeys();
        registerEvents();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) ->
                SkytopCommands.register(dispatcher, core));
    }

    private void registerKeys() {
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("skytop", "main"));
        menuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.skytop.menu",
                InputConstants.Type.KEYSYM, DEFAULT_MENU_KEY, category));
    }

    private void registerEvents() {
        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            // Skytop only reads the text. It never cancels or edits a message.
            String text = Text.stripFormatting(message.getString());
            core.events().post(new Events.ChatEvent(text, overlay));
        });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                core.events().post(new Events.ConnectionEvent(true, core.platform().serverHost().orElse(""))));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                core.events().post(new Events.ConnectionEvent(false, "")));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> core.shutdown());
    }

    private void onTick(Minecraft client) {
        try {
            Supplier<Screen> pending = pendingScreen;
            if (pending != null) {
                pendingScreen = null;
                client.setScreenAndShow(pending.get());
            }
            while (menuKey.consumeClick()) {
                if (client.gui.screen() == null) {
                    client.setScreenAndShow(new HomeScreen(core));
                }
            }
            pollShortcuts(client);
            if (core.events().hasSubscribers(Events.TickEvent.class)) {
                core.events().post(new Events.TickEvent(client.level == null ? 0 : client.level.getGameTime()));
            }
        } catch (RuntimeException e) {
            Log.error("Tick handler failed", e);
        }
    }

    /**
     * Runs a shortcut when its key goes from up to down. Only in game with no screen open, so typing in
     * chat or in a menu never triggers anything. A held key fires once; the core adds a cooldown on top.
     */
    private void pollShortcuts(Minecraft client) {
        if (client.player == null || client.gui.screen() != null || client.getConnection() == null) {
            keyWasDown.clear();
            return;
        }
        for (ShortcutManager.Shortcut s : core.shortcuts().all()) {
            boolean down = InputConstants.isKeyDown(client.getWindow(), s.keyCode());
            boolean was = keyWasDown.getOrDefault(s.keyCode(), false);
            keyWasDown.put(s.keyCode(), down);
            if (down && !was) {
                core.shortcuts().onKeyPress(s.keyCode()).ifPresent(core.platform()::runCommand);
            }
        }
    }
}
