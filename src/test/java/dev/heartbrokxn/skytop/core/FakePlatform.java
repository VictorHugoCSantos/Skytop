package dev.heartbrokxn.skytop.core;

import dev.heartbrokxn.skytop.core.platform.PlatformApi;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Test double for the game. */
public final class FakePlatform implements PlatformApi {

    public long now = 1_000_000;
    public Optional<PlayerPos> pos = Optional.of(new PlayerPos(0, 64, 0, 0f, 0f));
    public Optional<String> host = Optional.of("mc.hypixel.net");
    public final List<ChatLine> chat = new ArrayList<>();
    public final List<String> commands = new ArrayList<>();
    public Optional<InventoryUsage> inventory = Optional.empty();
    public java.util.List<String> hotbar = java.util.List.of();
    public final List<String> opened = new ArrayList<>();
    public boolean canOpenUrl = true;
    public Optional<java.nio.file.Path> jar = Optional.empty();

    @Override
    public boolean openUrl(String httpsUrl) {
        if (canOpenUrl) {
            opened.add(httpsUrl);
        }
        return canOpenUrl;
    }

    @Override
    public Optional<java.nio.file.Path> modJarPath() {
        return jar;
    }

    @Override
    public java.util.List<String> hotbarItemNames() {
        return hotbar;
    }

    @Override
    public Optional<InventoryUsage> inventoryUsage() {
        return inventory;
    }

    @Override
    public Optional<PlayerPos> playerPosition() {
        return pos;
    }

    @Override
    public Optional<String> playerName() {
        return Optional.of("Tester");
    }

    @Override
    public Optional<String> serverHost() {
        return host;
    }

    @Override
    public void sendClientMessage(ChatLine line) {
        chat.add(line);
    }

    @Override
    public boolean runCommand(String commandWithoutSlash) {
        commands.add(commandWithoutSlash);
        return true;
    }

    @Override
    public boolean commandExists(String root) {
        return false;
    }

    @Override
    public long nowMillis() {
        return now;
    }
}
