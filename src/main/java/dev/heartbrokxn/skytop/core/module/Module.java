package dev.heartbrokxn.skytop.core.module;

import dev.heartbrokxn.skytop.core.event.EventBus;
import dev.heartbrokxn.skytop.core.hud.HudElementSpec;
import dev.heartbrokxn.skytop.core.settings.BooleanSetting;
import dev.heartbrokxn.skytop.core.settings.Setting;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * A self-contained feature. A module that is disabled holds no event subscriptions and runs no
 * background tasks, so it costs nothing and cannot affect any other module.
 */
public abstract class Module {

    private final String id;
    private final String name;
    private final String description;
    private final Category category;
    private final boolean alwaysOn;
    private final BooleanSetting enabled;
    private final List<Setting<?>> settings = new ArrayList<>();
    private final List<EventBus.Subscription> subscriptions = new ArrayList<>();
    private ModuleContext context;
    private ModuleManager manager;

    protected Module(String id, String name, String description, Category category, boolean defaultEnabled,
                     boolean alwaysOn) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.category = category;
        this.alwaysOn = alwaysOn;
        this.enabled = new BooleanSetting("enabled", "Enabled", "Turns the whole module on or off.",
                alwaysOn || defaultEnabled);
    }

    protected Module(String id, String name, String description, Category category, boolean defaultEnabled) {
        this(id, name, description, category, defaultEnabled, false);
    }

    public final String id() {
        return id;
    }

    public final String name() {
        return name;
    }

    public final String description() {
        return description;
    }

    public final Category category() {
        return category;
    }

    /** True for core settings that cannot be switched off. */
    public final boolean isAlwaysOn() {
        return alwaysOn;
    }

    public final boolean isEnabled() {
        return alwaysOn || enabled.get();
    }

    final BooleanSetting enabledSetting() {
        return enabled;
    }

    /** All settings except the enabled flag, in display order. */
    public final List<Setting<?>> settings() {
        return List.copyOf(settings);
    }

    protected final <S extends Setting<?>> S setting(S setting) {
        settings.add(setting);
        setting.onChange(v -> requestSave());
        return setting;
    }

    final void attach(ModuleContext context, ModuleManager manager) {
        this.context = context;
        this.manager = manager;
        enabled.onChange(v -> requestSave());
    }

    protected final ModuleContext ctx() {
        if (context == null) {
            throw new IllegalStateException("module not attached: " + id);
        }
        return context;
    }

    protected final void requestSave() {
        if (context != null) {
            context.requestSave();
        }
    }

    /**
     * Subscribes to an event for as long as the module stays enabled. Handler failures are attributed
     * to this module and never reach other modules.
     */
    protected final <T> void listen(Class<T> type, Consumer<T> handler) {
        subscriptions.add(ctx().events().subscribe(type, event -> {
            if (manager == null) {
                handler.accept(event);
            } else {
                manager.guard(this, () -> handler.accept(event));
            }
        }));
    }

    /** Called when the module becomes enabled (including at startup). */
    protected void onEnable() {}

    /** Called when the module becomes disabled. Subscriptions are closed automatically afterwards. */
    protected void onDisable() {}

    /** Extra persistent data beyond settings (e.g. waypoints). {@code null} when the module has none. */
    public com.google.gson.JsonElement dataToJson() {
        return null;
    }

    /** Restores what {@link #dataToJson()} wrote. Must tolerate missing or malformed input. */
    public void dataFromJson(com.google.gson.JsonElement element) {}

    /** HUD elements this module offers. Registered once, drawn only while the module is enabled. */
    public List<HudElementSpec> hudElements() {
        return List.of();
    }

    final void activate() {
        onEnable();
    }

    final void deactivate() {
        try {
            onDisable();
        } finally {
            for (EventBus.Subscription s : subscriptions) {
                s.close();
            }
            subscriptions.clear();
        }
    }

    /** Whether this module should act right now, given the "Hypixel only" master switch. */
    protected final boolean shouldAct() {
        return isEnabled() && (!ctx().requireHypixel() || ctx().platform().onHypixel());
    }
}
