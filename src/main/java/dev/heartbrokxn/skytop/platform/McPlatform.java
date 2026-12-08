package dev.heartbrokxn.skytop.platform;

import dev.heartbrokxn.skytop.core.log.Log;
import dev.heartbrokxn.skytop.core.platform.PlatformApi;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Util;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;

/**
 * The only {@link PlatformApi} implementation. It deliberately reads nothing but position, the in-game
 * player name and the server address. It never touches {@code Minecraft#getUser()}, the game profile
 * or any other authentication data. The build's {@code securityScan} task enforces this.
 */
public final class McPlatform implements PlatformApi {

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    @Override
    public Optional<PlayerPos> playerPosition() {
        LocalPlayer p = mc().player;
        if (p == null) {
            return Optional.empty();
        }
        return Optional.of(new PlayerPos(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot()));
    }

    @Override
    public Optional<InventoryUsage> inventoryUsage() {
        LocalPlayer p = mc().player;
        if (p == null) {
            return Optional.empty();
        }
        var items = p.getInventory().getNonEquipmentItems();
        int used = 0;
        for (int i = 0; i < items.size(); i++) {
            if (!items.get(i).isEmpty()) {
                used++;
            }
        }
        return Optional.of(new InventoryUsage(used, items.size()));
    }

    @Override
    public java.util.List<String> hotbarItemNames() {
        LocalPlayer p = mc().player;
        if (p == null) {
            return java.util.List.of();
        }
        java.util.List<String> names = new java.util.ArrayList<>(9);
        for (int i = 0; i < 9; i++) {
            var stack = p.getInventory().getItem(i);
            names.add(stack.isEmpty() ? "" : stack.getHoverName().getString());
        }
        return names;
    }

    @Override
    public Optional<String> playerName() {
        LocalPlayer p = mc().player;
        return p == null ? Optional.empty() : Optional.of(p.getPlainTextName());
    }

    @Override
    public Optional<String> serverHost() {
        ServerData data = mc().getCurrentServer();
        if (data == null || data.ip == null || data.ip.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(normalizeHost(data.ip));
    }

    /** {@code "MC.Hypixel.NET:25565."} becomes {@code "mc.hypixel.net"}. */
    public static String normalizeHost(String address) {
        String host = address.strip().toLowerCase(Locale.ROOT);
        if (host.startsWith("[")) {
            int end = host.indexOf(']');
            return end > 0 ? host.substring(1, end) : host;
        }
        int colon = host.lastIndexOf(':');
        if (colon > 0 && host.indexOf(':') == colon) {
            host = host.substring(0, colon);
        }
        while (host.endsWith(".")) {
            host = host.substring(0, host.length() - 1);
        }
        return host;
    }

    @Override
    public void sendClientMessage(ChatLine line) {
        Minecraft client = mc();
        client.execute(() -> {
            LocalPlayer player = client.player;
            if (player != null) {
                player.sendSystemMessage(toComponent(line));
            }
        });
    }

    static Component toComponent(ChatLine line) {
        MutableComponent text = Component.literal(line.text());
        Style style = Style.EMPTY;
        switch (line.click()) {
            case OPEN_URL -> {
                URI uri = safeHttpsUri(line.clickValue());
                if (uri != null) {
                    style = style.withClickEvent(new ClickEvent.OpenUrl(uri));
                }
            }
            case SUGGEST_COMMAND, RUN_COMMAND -> {
                // Never run anything on a click. A click only fills the chat box so the player confirms it.
                String cmd = line.clickValue().startsWith("/") ? line.clickValue() : "/" + line.clickValue();
                style = style.withClickEvent(new ClickEvent.SuggestCommand(cmd));
            }
            case COPY_TEXT -> style = style.withClickEvent(new ClickEvent.CopyToClipboard(line.clickValue()));
            case NONE -> { }
        }
        if (!line.hoverText().isEmpty()) {
            style = style.withHoverEvent(new HoverEvent.ShowText(Component.literal(line.hoverText())));
        }
        return text.setStyle(style);
    }

    /** Only https links are ever made clickable. */
    static URI safeHttpsUri(String value) {
        try {
            URI uri = URI.create(value);
            if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null) {
                return uri;
            }
        } catch (IllegalArgumentException ignored) {
            // fall through
        }
        Log.warn("Refused to make a non-https link clickable");
        return null;
    }

    /** Hosts the menus may open in the browser: the two profile sites and GitHub (release page). */
    private static final java.util.Set<String> OPENABLE_HOSTS = java.util.Set.of("sky.shiiyu.moe", "plancke.io", "github.com");

    @Override
    public boolean openUrl(String httpsUrl) {
        URI uri = httpsUrl == null ? null : safeHttpsUri(httpsUrl);
        if (uri == null || !OPENABLE_HOSTS.contains(uri.getHost().toLowerCase(Locale.ROOT))) {
            return false;
        }
        Minecraft client = mc();
        client.execute(() -> Util.getPlatform().openUri(uri));
        return true;
    }

    @Override
    public Optional<Path> modJarPath() {
        Optional<ModContainer> container = FabricLoader.getInstance().getModContainer("skytop");
        if (container.isPresent()) {
            for (Path p : container.get().getOrigin().getPaths()) {
                if (p.toString().endsWith(".jar") && Files.isRegularFile(p)) {
                    return Optional.of(p);
                }
            }
        }
        return Optional.empty();
    }

    @Override
    public boolean runCommand(String commandWithoutSlash) {
        Minecraft client = mc();
        ClientPacketListener connection = client.getConnection();
        if (connection == null || commandWithoutSlash == null || commandWithoutSlash.isBlank()) {
            return false;
        }
        String cmd = commandWithoutSlash.startsWith("/") ? commandWithoutSlash.substring(1) : commandWithoutSlash;
        client.execute(() -> {
            ClientPacketListener c = client.getConnection();
            if (c != null) {
                c.sendCommand(cmd);
            }
        });
        return true;
    }

    @Override
    public boolean commandExists(String root) {
        ClientPacketListener connection = mc().getConnection();
        if (connection == null || connection.getCommands() == null) {
            return false;
        }
        return connection.getCommands().getRoot().getChild(root) != null;
    }
}
