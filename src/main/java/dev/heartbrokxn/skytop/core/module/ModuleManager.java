package dev.heartbrokxn.skytop.core.module;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.heartbrokxn.skytop.core.log.Log;
import dev.heartbrokxn.skytop.core.notify.NotificationCenter;
import dev.heartbrokxn.skytop.core.settings.Setting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Registers modules, switches them on and off, persists their settings, and isolates their failures. */
public final class ModuleManager {

    /** A module that throws this many times in a row is switched off automatically. */
    public static final int MAX_FAILURES = 5;

    private final ModuleContext context;
    private final Map<String, Module> modules = new LinkedHashMap<>();
    private final Map<String, Integer> failures = new HashMap<>();
    private final NotificationCenter notifications;

    public ModuleManager(ModuleContext context, NotificationCenter notifications) {
        this.context = context;
        this.notifications = notifications;
    }

    public void register(Module module) {
        if (modules.containsKey(module.id())) {
            throw new IllegalArgumentException("duplicate module id: " + module.id());
        }
        module.attach(context, this);
        modules.put(module.id(), module);
    }

    public List<Module> all() {
        return List.copyOf(modules.values());
    }

    public Optional<Module> find(String id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(modules.get(id.strip().toLowerCase(Locale.ROOT)));
    }

    @SuppressWarnings("unchecked")
    public <M extends Module> M require(Class<M> type) {
        for (Module m : modules.values()) {
            if (type.isInstance(m)) {
                return (M) m;
            }
        }
        throw new IllegalStateException("module not registered: " + type.getSimpleName());
    }

    /** Starts every module that is enabled in the current configuration. */
    public void startEnabled() {
        for (Module m : modules.values()) {
            if (m.isEnabled()) {
                activateGuarded(m);
            }
        }
    }

    public void stopAll() {
        for (Module m : modules.values()) {
            if (m.isEnabled()) {
                deactivateGuarded(m);
            }
        }
    }

    /** Switches a module on or off and persists the choice. Returns false for unknown or locked modules. */
    public boolean setEnabled(String id, boolean on) {
        Optional<Module> found = find(id);
        if (found.isEmpty()) {
            return false;
        }
        Module m = found.get();
        if (m.isAlwaysOn()) {
            return false;
        }
        boolean was = m.isEnabled();
        if (was == on) {
            return true;
        }
        if (on) {
            failures.remove(m.id());
            m.enabledSetting().set(true);
            activateGuarded(m);
        } else {
            m.enabledSetting().set(false);
            deactivateGuarded(m);
        }
        return true;
    }

    /** Toggles and returns the new state, or empty for unknown/locked modules. */
    public Optional<Boolean> toggle(String id) {
        Optional<Module> found = find(id);
        if (found.isEmpty() || found.get().isAlwaysOn()) {
            return Optional.empty();
        }
        boolean next = !found.get().isEnabled();
        setEnabled(id, next);
        return Optional.of(found.get().isEnabled());
    }

    /** Runs {@code action} on behalf of {@code module}; repeated failures disable the module. */
    void guard(Module module, Runnable action) {
        try {
            action.run();
            failures.remove(module.id());
        } catch (Throwable t) {
            int count = failures.merge(module.id(), 1, Integer::sum);
            Log.error("Module '" + module.id() + "' failed (" + count + "/" + MAX_FAILURES + ")", t);
            if (count >= MAX_FAILURES && !module.isAlwaysOn()) {
                failures.remove(module.id());
                setEnabled(module.id(), false);
                notifications.error("Skytop", "Module '" + module.name()
                        + "' was disabled after repeated errors. See the game log.");
            }
        }
    }

    private void activateGuarded(Module m) {
        try {
            m.activate();
        } catch (Throwable t) {
            Log.error("Module '" + m.id() + "' failed to start", t);
            m.deactivate();
            if (!m.isAlwaysOn()) {
                m.enabledSetting().set(false);
            }
        }
    }

    private void deactivateGuarded(Module m) {
        try {
            m.deactivate();
        } catch (Throwable t) {
            Log.error("Module '" + m.id() + "' failed to stop", t);
        }
    }

    // ---- persistence ----

    public JsonObject toJson() {
        JsonObject root = new JsonObject();
        for (Module m : modules.values()) {
            JsonObject mo = new JsonObject();
            if (!m.isAlwaysOn()) {
                mo.addProperty("enabled", m.isEnabled());
            }
            JsonObject so = new JsonObject();
            for (Setting<?> s : m.settings()) {
                so.add(s.key(), s.toJson());
            }
            mo.add("settings", so);
            JsonElement extra = m.dataToJson();
            if (extra != null) {
                mo.add("data", extra);
            }
            root.add(m.id(), mo);
        }
        return root;
    }

    /**
     * Applies stored values. Unknown modules and keys are ignored, invalid values fall back to defaults.
     * Does not start or stop modules; call {@link #stopAll()} before and {@link #startEnabled()} after.
     */
    public void fromJson(JsonElement element) {
        JsonObject root = element != null && element.isJsonObject() ? element.getAsJsonObject() : new JsonObject();
        for (Module m : modules.values()) {
            JsonObject mo = root.has(m.id()) && root.get(m.id()).isJsonObject()
                    ? root.getAsJsonObject(m.id()) : new JsonObject();
            m.enabledSetting().fromJson(mo.get("enabled"));
            JsonObject so = mo.has("settings") && mo.get("settings").isJsonObject()
                    ? mo.getAsJsonObject("settings") : new JsonObject();
            for (Setting<?> s : m.settings()) {
                s.fromJson(so.get(s.key()));
            }
            m.dataFromJson(mo.get("data"));
        }
    }

    /** Puts every module back to its default settings and enabled state. */
    public void resetToDefaults() {
        fromJson(new JsonObject());
    }

    public List<String> ids() {
        return new ArrayList<>(modules.keySet());
    }
}
