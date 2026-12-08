package dev.heartbrokxn.skytop.core.platform;

import java.util.Optional;

/**
 * Everything the core needs from the running game. The only implementation that touches Minecraft
 * is {@code platform.McPlatform}; tests use a fake. Note that nothing in this interface exposes
 * authentication or session data, by design.
 */
public interface PlatformApi {

    /** Player position and view direction. {@code yaw} follows Minecraft: 0 = south, 90 = west. */
    record PlayerPos(double x, double y, double z, float yaw, float pitch) {}

    /** What happens when the user clicks a chat message. */
    enum ClickKind { NONE, OPEN_URL, RUN_COMMAND, SUGGEST_COMMAND, COPY_TEXT }

    /** A local-only chat line, optionally clickable. */
    record ChatLine(String text, ClickKind click, String clickValue, String hoverText) {
        public static ChatLine plain(String text) {
            return new ChatLine(text, ClickKind.NONE, "", "");
        }

        public static ChatLine link(String text, String url, String hover) {
            return new ChatLine(text, ClickKind.OPEN_URL, url, hover);
        }

        public static ChatLine command(String text, String command, String hover) {
            return new ChatLine(text, ClickKind.RUN_COMMAND, command, hover);
        }
    }

    /** How many of the main inventory slots (hotbar included) hold an item. */
    record InventoryUsage(int used, int total) {}

    Optional<PlayerPos> playerPosition();

    /** Read-only inventory fullness. Empty when unknown. */
    default Optional<InventoryUsage> inventoryUsage() {
        return Optional.empty();
    }

    /** The in-game name of the player. Never an account identifier or session value. */
    Optional<String> playerName();

    /** Plain display names of the nine hotbar slots (empty strings for empty slots); empty list when unknown. */
    default java.util.List<String> hotbarItemNames() {
        return java.util.List.of();
    }

    /** Lower-case host of the current multiplayer server, empty in singleplayer or when disconnected. */
    Optional<String> serverHost();

    /** Shows a line in the local chat only. Nothing is sent to any server. */
    void sendClientMessage(ChatLine line);

    /**
     * Runs a command as if the player typed it (without the leading slash). Client-side commands are
     * handled locally, everything else is sent to the server exactly like a normal command.
     */
    boolean runCommand(String commandWithoutSlash);

    /**
     * True when the command dispatcher the client currently knows (server commands, and client commands
     * where the platform can tell) already has a command with this root name. Used only for diagnostics.
     */
    boolean commandExists(String root);

    /**
     * Opens an https page in the player's browser. Returns false when the platform cannot or when the
     * address is not an https address. Only the profile viewer uses this, with addresses built by Skytop.
     */
    default boolean openUrl(String httpsUrl) {
        return false;
    }

    /** The jar Skytop is running from, when it runs from a file (not from a development environment). */
    default Optional<java.nio.file.Path> modJarPath() {
        return Optional.empty();
    }

    default long nowMillis() {
        return System.currentTimeMillis();
    }

    default boolean onHypixel() {
        return serverHost().map(h -> h.equals("hypixel.net") || h.endsWith(".hypixel.net")).orElse(false);
    }
}
