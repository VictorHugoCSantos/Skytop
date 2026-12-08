package dev.heartbrokxn.skytop.core.module;

public enum Category {
    GENERAL("General"),
    SKYBLOCK("SkyBlock"),
    HUD("HUD & Info"),
    NOTIFICATIONS("Notifications"),
    SECURITY("Security & Privacy");

    private final String displayName;

    Category(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
