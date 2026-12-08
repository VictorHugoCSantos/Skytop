package dev.heartbrokxn.skytop.core.modules;

import dev.heartbrokxn.skytop.core.cache.CachedResource;
import dev.heartbrokxn.skytop.core.log.Log;
import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.module.Module;

import java.util.Optional;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Shared behaviour of modules that follow one public Hypixel endpoint: a {@link CachedResource} (disk cache,
 * back-off, last known good copy) polled by the shared scheduler at a slow interval. Nothing runs while the
 * module is off. The saved copy is read from disk first, so data is available before any download.
 */
abstract class FeedModule<T> extends Module {

    /** What the interface shows about the data. */
    public record Status(String message, boolean stale, long savedAt) {}

    private volatile T value;
    private volatile Status status = new Status("No data yet.", true, 0);
    private CachedResource<T> resource;
    private ScheduledFuture<?> task;

    protected FeedModule(String id, String name, String description, Category category) {
        super(id, name, description, category, false);
    }

    /** Cache entry name (letters, digits, dashes). */
    protected abstract String cacheName();

    protected abstract String endpoint();

    protected abstract T parse(String text) throws IllegalArgumentException;

    /** Minutes between downloads. Read each pass, so a setting change applies without a restart. */
    protected abstract int refreshMinutes();

    protected abstract int maxBytes();

    /** Called on the worker thread whenever a different value became available. */
    protected void onValue(T next) {}

    /** Called on every pass (about once a minute, no network involved) while a value exists. */
    protected void onPass(T current) {}

    public final Optional<T> value() {
        return Optional.ofNullable(value);
    }

    public final Status status() {
        return status;
    }

    @Override
    protected void onEnable() {
        resource = new CachedResource<>(cacheName(), endpoint(), refreshMinutes() * 60_000L, maxBytes(),
                ctx().cache(), ctx().fetcher(), this::parse, ctx().platform()::nowMillis);
        task = ctx().scheduler().scheduleWithFixedDelay(this::tickSafely, 1, 60, TimeUnit.SECONDS);
    }

    @Override
    protected void onDisable() {
        if (task != null) {
            task.cancel(false);
            task = null;
        }
        resource = null;
    }

    private void tickSafely() {
        try {
            tick(false);
        } catch (Throwable t) {
            Log.warn(name() + " update failed", t);
        }
    }

    /** One pass. Without {@code force} it only downloads when the saved copy is older than the interval. */
    public final void tick(boolean force) {
        CachedResource<T> r = resource;
        if (r == null || (!force && !shouldAct())) {
            return;
        }
        r.setTtlMillis(refreshMinutes() * 60_000L);
        CachedResource.Result<T> result = r.get(force, force);
        if (result.ok()) {
            T next = result.value().orElseThrow();
            boolean changed = next != value;
            value = next;
            String m = result.message().isEmpty() ? (result.stale() ? "Older data." : "Up to date.") : result.message();
            status = new Status(m, result.stale(), result.savedAt());
            if (changed) {
                onValue(next);
            }
        } else {
            status = new Status(result.message().isEmpty() ? "No data." : result.message(), true, status.savedAt());
        }
        T current = value;
        if (current != null) {
            onPass(current);
        }
    }
}
