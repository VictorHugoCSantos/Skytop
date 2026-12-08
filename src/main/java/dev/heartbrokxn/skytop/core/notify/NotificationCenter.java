package dev.heartbrokxn.skytop.core.notify;

import dev.heartbrokxn.skytop.core.log.Redactor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * Collects notifications and keeps the ones that are still visible (toasts) plus a short history.
 * Thread-safe. All text passes through {@link Redactor}.
 */
public final class NotificationCenter {

    public enum Level { INFO, SUCCESS, WARNING, ERROR }

    public record Notification(long id, Level level, String title, String message, long createdAt, long expiresAt) {}

    public static final int MAX_VISIBLE = 5;
    public static final int MAX_HISTORY = 50;
    public static final long DEFAULT_DURATION_MS = 6_000;

    private final LongSupplier clock;
    private final List<Notification> visible = new ArrayList<>();
    private final List<Notification> history = new ArrayList<>();
    private long nextId = 1;
    private boolean enabled = true;
    private long durationMs = DEFAULT_DURATION_MS;

    public NotificationCenter() {
        this(System::currentTimeMillis);
    }

    public NotificationCenter(LongSupplier clock) {
        this.clock = clock;
    }

    public synchronized void configure(boolean toastsEnabled, long durationMillis) {
        this.enabled = toastsEnabled;
        this.durationMs = Math.max(1_000, Math.min(60_000, durationMillis));
    }

    public void info(String title, String message) {
        post(Level.INFO, title, message);
    }

    public void success(String title, String message) {
        post(Level.SUCCESS, title, message);
    }

    public void warn(String title, String message) {
        post(Level.WARNING, title, message);
    }

    public void error(String title, String message) {
        post(Level.ERROR, title, message);
    }

    public synchronized Notification post(Level level, String title, String message) {
        long now = clock.getAsLong();
        Notification n = new Notification(nextId++, level, Redactor.redact(title), Redactor.redact(message),
                now, now + durationMs);
        history.add(n);
        while (history.size() > MAX_HISTORY) {
            history.remove(0);
        }
        if (enabled) {
            visible.add(n);
            while (visible.size() > MAX_VISIBLE) {
                visible.remove(0);
            }
        }
        return n;
    }

    /** Notifications that should be drawn right now. Expired ones are dropped. */
    public synchronized List<Notification> visible() {
        long now = clock.getAsLong();
        visible.removeIf(n -> n.expiresAt() <= now);
        return List.copyOf(visible);
    }

    public synchronized List<Notification> history() {
        return List.copyOf(history);
    }

    public synchronized void clearVisible() {
        visible.clear();
    }
}
