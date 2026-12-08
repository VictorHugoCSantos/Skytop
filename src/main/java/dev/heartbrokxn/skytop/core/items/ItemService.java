package dev.heartbrokxn.skytop.core.items;

import dev.heartbrokxn.skytop.core.cache.CacheStore;
import dev.heartbrokxn.skytop.core.cache.CachedResource;
import dev.heartbrokxn.skytop.core.log.Log;
import dev.heartbrokxn.skytop.core.net.HttpFetcher;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;

/**
 * Keeps the SkyBlock item list available for the features that need it (the item browser and item
 * validation). Nothing happens until one of them is switched on: the service then reads the saved copy from
 * disk and, if that copy is older than the refresh interval and automatic updates are allowed, downloads a new
 * one in the background. A failed or unusable download never replaces the saved copy.
 */
public final class ItemService {

    public static final String ENDPOINT = "https://api.hypixel.net/v2/resources/skyblock/items";
    static final String CACHE_NAME = "skyblock-items";
    private static final int MAX_BYTES = 16 * 1024 * 1024;

    /** What the interface shows about the data. */
    public record Status(String message, boolean stale, boolean loading, long savedAt) {}

    private final CachedResource<ItemCatalog> resource;
    private final ScheduledExecutorService scheduler;
    private final IntSupplier refreshHours;
    private final BooleanSupplier autoUpdate;
    private final List<Consumer<ItemCatalog>> listeners = new CopyOnWriteArrayList<>();

    private volatile ItemCatalog catalog = ItemCatalog.empty();
    private volatile Status status = new Status("Not loaded.", true, false, 0);
    private int users;
    private ScheduledFuture<?> task;

    public ItemService(CacheStore cache, HttpFetcher http, ScheduledExecutorService scheduler, LongSupplier clock,
                       IntSupplier refreshHours, BooleanSupplier autoUpdate) {
        this.scheduler = scheduler;
        this.refreshHours = refreshHours;
        this.autoUpdate = autoUpdate;
        this.resource = new CachedResource<>(CACHE_NAME, ENDPOINT, refreshHours.getAsInt() * 3_600_000L, MAX_BYTES,
                cache, http, ItemCatalogParser::parse, clock);
    }

    public ItemCatalog catalog() {
        return catalog;
    }

    public Status status() {
        return status;
    }

    /** Called (on a worker thread) whenever a new catalog becomes available. */
    public void addListener(Consumer<ItemCatalog> listener) {
        listeners.add(listener);
        if (!catalog.isEmpty()) {
            listener.accept(catalog);
        }
    }

    public void removeListener(Consumer<ItemCatalog> listener) {
        listeners.remove(listener);
    }

    /** A feature that needs item data is now on. The first one starts loading. */
    public synchronized void acquire() {
        users++;
        if (users == 1) {
            task = scheduler.scheduleWithFixedDelay(this::tickSafely, 0, 1, TimeUnit.HOURS);
        }
    }

    public synchronized void release() {
        users = Math.max(0, users - 1);
        if (users == 0 && task != null) {
            task.cancel(false);
            task = null;
        }
    }

    public synchronized int users() {
        return users;
    }

    private void tickSafely() {
        try {
            tick(false);
        } catch (Throwable t) {
            Log.warn("Item data update failed", t);
        }
    }

    /** One pass: disk first, network only if allowed and needed. Public so tests can drive it. */
    public void tick(boolean force) {
        resource.setTtlMillis(refreshHours.getAsInt() * 3_600_000L);
        Status current = status;
        status = new Status(current.message(), current.stale(), true, current.savedAt());
        CachedResource.Result<ItemCatalog> result = force || autoUpdate.getAsBoolean()
                ? resource.get(force, force) : resource.loadCached();
        publish(result);
    }

    /** Downloads now (manual refresh), ignoring the refresh interval and any back-off. */
    public void refreshNow() {
        try {
            tick(true);
        } catch (Throwable t) {
            Log.warn("Item data refresh failed", t);
            status = new Status("Refresh failed.", true, false, status.savedAt());
        }
    }

    private void publish(CachedResource.Result<ItemCatalog> result) {
        if (result.ok()) {
            ItemCatalog next = result.value().orElseThrow();
            boolean changed = next != catalog;
            catalog = next;
            String note = result.message().isEmpty() ? (result.stale() ? "Older data." : "Up to date.") : result.message();
            status = new Status(note + " " + next.size() + " items.", result.stale(), false, result.savedAt());
            if (changed) {
                for (Consumer<ItemCatalog> l : listeners) {
                    try {
                        l.accept(next);
                    } catch (RuntimeException e) {
                        Log.warn("Item listener failed", e);
                    }
                }
            }
        } else {
            boolean enabledDownload = autoUpdate.getAsBoolean();
            String m = result.message().isEmpty() ? "No item data." : result.message();
            if (!enabledDownload && catalog.isEmpty()) {
                m = "No item data yet. Press Refresh to download it.";
            }
            status = new Status(m, true, false, status.savedAt());
        }
    }
}
