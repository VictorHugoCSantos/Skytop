package dev.heartbrokxn.skytop.core.config;

import com.google.gson.JsonObject;

/**
 * Upgrades older configuration files step by step, one schema version at a time. Each step only touches
 * what changed; unknown keys are always preserved. A file written by a newer Skytop is never rewritten
 * here, so a downgrade does not destroy settings it cannot understand.
 */
public final class ConfigMigrations {

    private ConfigMigrations() {}

    /** Schema version stored in the file; files without a valid number count as version 1. */
    public static int versionOf(JsonObject root) {
        try {
            int v = root.get("schema").getAsInt();
            return v < 1 ? 1 : v;
        } catch (RuntimeException e) {
            return 1;
        }
    }

    /**
     * Brings {@code root} up to {@code target}. Returns the same object, changed in place. A version above
     * {@code target} is left untouched.
     */
    public static JsonObject migrate(JsonObject root, int target) {
        int version = versionOf(root);
        while (version < target) {
            switch (version) {
                case 1 -> v1ToV2(root);
                default -> { }
            }
            version++;
            root.addProperty("schema", version);
        }
        return root;
    }

    /**
     * 1 -> 2: Skytop 1.2 shows a one-time welcome message on first install. A file from 1.0 or 1.1 belongs to
     * someone who already uses the mod, so it is marked as welcomed.
     */
    private static void v1ToV2(JsonObject root) {
        JsonObject meta = root.has("meta") && root.get("meta").isJsonObject()
                ? root.getAsJsonObject("meta") : new JsonObject();
        if (!meta.has("welcomed")) {
            meta.addProperty("welcomed", true);
        }
        root.add("meta", meta);
    }
}
