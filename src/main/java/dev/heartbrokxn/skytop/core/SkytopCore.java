package dev.heartbrokxn.skytop.core;

import com.google.gson.JsonObject;
import dev.heartbrokxn.skytop.core.config.ConfigManager;
import dev.heartbrokxn.skytop.core.event.EventBus;
import dev.heartbrokxn.skytop.core.event.Events;
import dev.heartbrokxn.skytop.core.hud.HudElementSpec;
import dev.heartbrokxn.skytop.core.hud.LayoutManager;
import dev.heartbrokxn.skytop.core.log.Log;
import dev.heartbrokxn.skytop.core.module.Module;
import dev.heartbrokxn.skytop.core.module.ModuleContext;
import dev.heartbrokxn.skytop.core.module.ModuleManager;
import dev.heartbrokxn.skytop.core.modules.AlertsModule;
import dev.heartbrokxn.skytop.core.modules.BazaarModule;
import dev.heartbrokxn.skytop.core.modules.InventoryModule;
import dev.heartbrokxn.skytop.core.modules.CoreModule;
import dev.heartbrokxn.skytop.core.modules.InfoModule;
import dev.heartbrokxn.skytop.core.modules.ProfileViewerModule;
import dev.heartbrokxn.skytop.core.modules.SlayerModule;
import dev.heartbrokxn.skytop.core.modules.UpdateModule;
import dev.heartbrokxn.skytop.core.modules.WaypointsModule;
import dev.heartbrokxn.skytop.core.net.SecureHttp;
import dev.heartbrokxn.skytop.core.notify.NotificationCenter;
import dev.heartbrokxn.skytop.core.p2p.P2pService;
import dev.heartbrokxn.skytop.core.platform.PlatformApi;
import dev.heartbrokxn.skytop.core.shortcut.ShortcutManager;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Composition root of the Skytop core. Contains no Minecraft code, so it can be created and tested
 * with a fake {@link PlatformApi}. The platform layer builds one instance at startup.
 */
public final class SkytopCore {

    public static final String VERSION = "1.1-beta";
    private static final long SAVE_DELAY_MS = 1_500;

    private final PlatformApi platform;
    private final EventBus events = new EventBus();
    private final NotificationCenter notifications;
    private final SecureHttp http;
    private final ConfigManager config;
    private final LayoutManager layouts = new LayoutManager();
    private final ShortcutManager shortcuts;
    private final ScheduledExecutorService scheduler;
    private final ModuleManager modules;
    private final AtomicBoolean savePending = new AtomicBoolean();
    private volatile boolean loading;
    private volatile String lastLoadNote = "";

    private final CoreModule coreModule = new CoreModule();
    private final BazaarModule bazaar = new BazaarModule();
    private final InventoryModule inventory = new InventoryModule();
    private final SlayerModule slayer = new SlayerModule();
    private final WaypointsModule waypoints = new WaypointsModule();
    private final AlertsModule alerts = new AlertsModule();
    private final InfoModule info = new InfoModule();
    private final ProfileViewerModule profileViewer = new ProfileViewerModule();
    private final UpdateModule updates = new UpdateModule();
    private final P2pService p2p = P2pService.unavailable();

    public SkytopCore(PlatformApi platform, Path configDir) {
        this(platform, configDir, new SecureHttp());
    }

    public SkytopCore(PlatformApi platform, Path configDir, SecureHttp http) {
        this.platform = platform;
        this.http = http;
        this.notifications = new NotificationCenter(platform::nowMillis);
        this.config = new ConfigManager(configDir);
        this.shortcuts = new ShortcutManager(platform::nowMillis);
        this.scheduler = Executors.newScheduledThreadPool(2, r -> {
            Thread t = new Thread(r, "Skytop-worker");
            t.setDaemon(true);
            return t;
        });
        this.modules = new ModuleManager(new Context(), notifications);
        layouts.setChangeListener(this::requestSave);
        shortcuts.setChangeListener(this::requestSave);
    }

    /** Registers modules, loads the configuration and starts everything that is enabled. */
    public void start() {
        for (Module m : new Module[] {coreModule, bazaar, slayer, waypoints, alerts, inventory, info, profileViewer, updates}) {
            modules.register(m);
            for (HudElementSpec spec : m.hudElements()) {
                layouts.register(spec);
            }
        }
        loadFromDisk();
        modules.startEnabled();
        Log.info("Skytop " + VERSION + " started with " + modules.all().size() + " modules.");
    }

    public void shutdown() {
        try {
            saveNow();
        } finally {
            modules.stopAll();
            scheduler.shutdownNow();
        }
    }

    // ---- persistence ----

    private JsonObject snapshot() {
        JsonObject root = new JsonObject();
        root.add("modules", modules.toJson());
        root.add("hud", layouts.toJson());
        root.add("shortcuts", shortcuts.toJson());
        return root;
    }

    private void apply(JsonObject data) {
        loading = true;
        try {
            modules.fromJson(data.get("modules"));
            layouts.fromJson(data.get("hud"));
            shortcuts.fromJson(data.get("shortcuts"));
        } finally {
            loading = false;
        }
    }

    private void loadFromDisk() {
        ConfigManager.LoadResult result = config.load();
        lastLoadNote = result.note();
        apply(result.data());
        if (result.source() != ConfigManager.LoadResult.Source.FILE && !result.note().isEmpty()) {
            Log.warn(result.note());
        }
        coreModule.apply();
    }

    /** Last message from loading the configuration (empty when everything was fine). */
    public String lastLoadNote() {
        return lastLoadNote;
    }

    /** Schedules a save shortly from now; many changes in a row cause one write. */
    public void requestSave() {
        if (loading || scheduler.isShutdown()) {
            return;
        }
        if (savePending.compareAndSet(false, true)) {
            try {
                scheduler.schedule(() -> {
                    savePending.set(false);
                    saveNow();
                }, SAVE_DELAY_MS, TimeUnit.MILLISECONDS);
            } catch (RuntimeException e) {
                savePending.set(false);
            }
        }
    }

    public synchronized void saveNow() {
        try {
            config.save(snapshot());
        } catch (IOException e) {
            Log.error("Could not save the Skytop configuration", e);
        }
    }

    /** Re-reads the file from disk. Returns the note from loading (may be empty). */
    public synchronized String reload() {
        modules.stopAll();
        loadFromDisk();
        modules.startEnabled();
        events.post(new Events.ConfigReloadedEvent());
        return lastLoadNote;
    }

    /** Restores every setting to its default after keeping a backup of the current file. */
    public synchronized Optional<Path> resetAll() throws IOException {
        saveNow();
        Optional<Path> backup = config.reset();
        modules.stopAll();
        loading = true;
        try {
            modules.resetToDefaults();
            layouts.resetAll();
            shortcuts.clear();
        } finally {
            loading = false;
        }
        coreModule.apply();
        modules.startEnabled();
        saveNow();
        events.post(new Events.ConfigReloadedEvent());
        return backup;
    }

    /** Restores settings from one of the automatic backups. Returns false when the name is not a valid backup. */
    public synchronized boolean restoreBackup(String fileName) {
        Optional<JsonObject> data = config.readBackup(fileName);
        if (data.isEmpty()) {
            return false;
        }
        saveNow();
        modules.stopAll();
        apply(data.get());
        coreModule.apply();
        modules.startEnabled();
        saveNow();
        events.post(new Events.ConfigReloadedEvent());
        return true;
    }

    // ---- accessors ----

    public PlatformApi platform() {
        return platform;
    }

    public EventBus events() {
        return events;
    }

    public NotificationCenter notifications() {
        return notifications;
    }

    public ModuleManager modules() {
        return modules;
    }

    public LayoutManager layouts() {
        return layouts;
    }

    public ShortcutManager shortcuts() {
        return shortcuts;
    }

    public ConfigManager config() {
        return config;
    }

    public CoreModule core() {
        return coreModule;
    }

    public InventoryModule inventory() {
        return inventory;
    }

    public BazaarModule bazaar() {
        return bazaar;
    }

    public SlayerModule slayer() {
        return slayer;
    }

    public WaypointsModule waypoints() {
        return waypoints;
    }

    public AlertsModule alerts() {
        return alerts;
    }

    public ProfileViewerModule profileViewer() {
        return profileViewer;
    }

    public UpdateModule updates() {
        return updates;
    }

    /** Always the "unavailable" implementation in 1.1-beta. */
    public P2pService p2p() {
        return p2p;
    }

    public ScheduledExecutorService scheduler() {
        return scheduler;
    }

    private final class Context implements ModuleContext {
        @Override
        public EventBus events() {
            return events;
        }

        @Override
        public PlatformApi platform() {
            return platform;
        }

        @Override
        public NotificationCenter notifications() {
            return notifications;
        }

        @Override
        public SecureHttp http() {
            return http;
        }

        @Override
        public ScheduledExecutorService scheduler() {
            return scheduler;
        }

        @Override
        public void requestSave() {
            SkytopCore.this.requestSave();
        }

        @Override
        public boolean requireHypixel() {
            return coreModule.hypixelOnly.on();
        }
    }
}
