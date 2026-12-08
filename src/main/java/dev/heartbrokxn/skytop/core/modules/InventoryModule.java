package dev.heartbrokxn.skytop.core.modules;

import dev.heartbrokxn.skytop.core.event.Events;
import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.module.Module;
import dev.heartbrokxn.skytop.core.platform.PlatformApi;
import dev.heartbrokxn.skytop.core.settings.IntSetting;

import java.util.Optional;

/** Warns once when the inventory fills up. Only reads how many slots are used; it never touches items. */
public final class InventoryModule extends Module {

    public final IntSetting thresholdPercent = setting(new IntSetting("thresholdPercent", "Warn at",
            "Show a warning when this share of your inventory slots is used.", 90, 50, 100, 5, "%"));
    public final IntSetting repeatSeconds = setting(new IntSetting("repeatSeconds", "Repeat after",
            "While the inventory stays full, warn again after this time.", 120, 10, 900, 10, "s"));

    private static final int CHECK_EVERY_TICKS = 20;

    private boolean armed = true;
    private long lastWarning;

    public InventoryModule() {
        super("invwarn", "Inventory warning", "Warns when your inventory is nearly full.", Category.NOTIFICATIONS, false);
    }

    @Override
    protected void onEnable() {
        armed = true;
        lastWarning = 0;
        listen(Events.TickEvent.class, e -> {
            if (e.tick() % CHECK_EVERY_TICKS == 0 && shouldAct()) {
                check();
            }
        });
    }

    /** Package-visible so tests can drive it without a tick loop. */
    void check() {
        Optional<PlatformApi.InventoryUsage> usage = ctx().platform().inventoryUsage();
        if (usage.isEmpty() || usage.get().total() <= 0) {
            return;
        }
        int used = usage.get().used();
        int total = usage.get().total();
        boolean full = used * 100L >= (long) thresholdPercent.value() * total;
        long now = ctx().platform().nowMillis();
        if (!full) {
            armed = true;
            return;
        }
        if (armed || now - lastWarning >= repeatSeconds.value() * 1000L) {
            armed = false;
            lastWarning = now;
            ctx().notifications().warn("Inventory almost full", used + " of " + total + " slots used.");
        }
    }
}
