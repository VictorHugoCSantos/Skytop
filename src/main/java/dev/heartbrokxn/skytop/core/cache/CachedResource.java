package dev.heartbrokxn.skytop.core.cache;

import dev.heartbrokxn.skytop.core.log.Log;
import dev.heartbrokxn.skytop.core.net.HttpFetcher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.function.LongSupplier;

/**
 * One remote JSON resource with a disk cache, a refresh interval and failure back-off.
 *
 * <ul>
 *   <li>A fresh cached copy is used without any request.</li>
 *   <li>A stale copy triggers one download; if it fails or the data does not validate, the last good copy
 *       is returned (marked stale) and nothing is overwritten.</li>
 *   <li>After a failure no new request is made for a growing pause (1, 2, 4... up to 15 minutes).</li>
 *   <li>Only data that the parser accepted is ever written to the cache.</li>
 * </ul>
 * Not thread-safe by itself: callers use it from a single background task.
 */
public final class CachedResource<T> {

    /** Turns downloaded text into a validated model, or throws when the data is unusable. */
    @FunctionalInterface
    public interface Parser<T> {
        T parse(String text) throws IllegalArgumentException;
    }

    /** What a lookup produced. {@code stale} is true when the data is older than the refresh interval. */
    public record Result<T>(Optional<T> value, boolean stale, boolean fromNetwork, String message, long savedAt) {
        public boolean ok() {
            return value.isPresent();
        }
    }

    private static final long MAX_BACKOFF_MS = 15 * 60_000L;

    private final String name;
    private final String url;
    private volatile long ttlMillis;
    private final int maxBytes;
    private final CacheStore cache;
    private final HttpFetcher http;
    private final Parser<T> parser;
    private final LongSupplier clock;

    private long nextAttemptAt;
    private int failures;
    private T memory;
    private long memorySavedAt;

    public CachedResource(String name, String url, long ttlMillis, int maxBytes, CacheStore cache, HttpFetcher http,
                          Parser<T> parser, LongSupplier clock) {
        this.name = name;
        this.url = url;
        this.ttlMillis = ttlMillis;
        this.maxBytes = maxBytes;
        this.cache = cache;
        this.http = http;
        this.parser = parser;
        this.clock = clock;
    }

    /** Loads from disk only. Never touches the network. */
    public Result<T> loadCached() {
        Optional<CacheStore.Entry> entry = cache.read(name);
        if (entry.isEmpty()) {
            return new Result<>(Optional.empty(), true, false, "No cached data yet.", 0);
        }
        try {
            T parsed = parser.parse(entry.get().text());
            memory = parsed;
            memorySavedAt = entry.get().savedAt();
            return new Result<>(Optional.of(parsed), !cache.isFresh(entry.get(), ttlMillis), false, "",
                    entry.get().savedAt());
        } catch (RuntimeException e) {
            cache.delete(name);
            return new Result<>(Optional.empty(), true, false, "Cached data was invalid and was discarded.", 0);
        }
    }

    /**
     * Returns usable data, downloading only when needed. {@code force} ignores the refresh interval (a manual
     * refresh) but still honours the failure back-off unless {@code ignoreBackoff} is also true.
     */
    public Result<T> get(boolean force, boolean ignoreBackoff) {
        long now = clock.getAsLong();
        Optional<CacheStore.Entry> entry = cache.read(name);
        if (entry.isPresent() && !force && cache.isFresh(entry.get(), ttlMillis)) {
            Result<T> cached = memoryOrParse(entry.get());
            if (cached.ok()) {
                return cached;
            }
        }
        if (!ignoreBackoff && now < nextAttemptAt) {
            return fallback(entry, "Waiting before retrying the download.");
        }
        try {
            byte[] body = http.fetch(url, maxBytes);
            T parsed = parser.parse(new String(body, StandardCharsets.UTF_8));
            cache.write(name, body, url);
            failures = 0;
            nextAttemptAt = 0;
            memory = parsed;
            memorySavedAt = clock.getAsLong();
            return new Result<>(Optional.of(parsed), false, true, "", memorySavedAt);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return fallback(entry, "Interrupted.");
        } catch (IOException | RuntimeException e) {
            failures++;
            nextAttemptAt = now + Math.min(MAX_BACKOFF_MS, 60_000L << Math.min(failures - 1, 10));
            Log.warn("Download of '" + name + "' failed: " + e.getClass().getSimpleName());
            return fallback(entry, e instanceof IOException ? "Could not reach the server." : "The server sent unusable data.");
        }
    }

    private Result<T> memoryOrParse(CacheStore.Entry entry) {
        if (memory != null && memorySavedAt == entry.savedAt()) {
            return new Result<>(Optional.of(memory), false, false, "", memorySavedAt);
        }
        try {
            T parsed = parser.parse(entry.text());
            memory = parsed;
            memorySavedAt = entry.savedAt();
            return new Result<>(Optional.of(parsed), false, false, "", memorySavedAt);
        } catch (RuntimeException e) {
            cache.delete(name);
            return new Result<>(Optional.empty(), true, false, "Cached data was invalid and was discarded.", 0);
        }
    }

    private Result<T> fallback(Optional<CacheStore.Entry> entry, String reason) {
        if (entry.isPresent()) {
            Result<T> cached = memoryOrParse(entry.get());
            if (cached.ok()) {
                return new Result<>(cached.value(), true, false, reason + " Showing the last saved data.", cached.savedAt());
            }
        }
        return new Result<>(Optional.empty(), true, false, reason, 0);
    }

    /** Changes the refresh interval, e.g. when the user edits the setting. */
    public void setTtlMillis(long value) {
        ttlMillis = Math.max(60_000L, value);
    }

    public long nextAttemptAt() {
        return nextAttemptAt;
    }
}
