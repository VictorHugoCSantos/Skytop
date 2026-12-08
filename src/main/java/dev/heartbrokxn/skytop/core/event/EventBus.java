package dev.heartbrokxn.skytop.core.event;

import dev.heartbrokxn.skytop.core.log.Log;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Minimal synchronous event bus. A handler that throws never prevents other handlers from running.
 * Handlers are keyed by the exact event class, which keeps dispatch O(handlers-for-that-event).
 */
public final class EventBus {

    /** Handle returned by {@link #subscribe}; closing it removes the handler. */
    public interface Subscription extends AutoCloseable {
        @Override
        void close();
    }

    private final Map<Class<?>, CopyOnWriteArrayList<Consumer<Object>>> handlers = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    public <T> Subscription subscribe(Class<T> type, Consumer<? super T> handler) {
        Consumer<Object> erased = (Consumer<Object>) handler;
        CopyOnWriteArrayList<Consumer<Object>> list =
                handlers.computeIfAbsent(type, k -> new CopyOnWriteArrayList<>());
        list.add(erased);
        return () -> list.remove(erased);
    }

    public boolean hasSubscribers(Class<?> type) {
        CopyOnWriteArrayList<Consumer<Object>> list = handlers.get(type);
        return list != null && !list.isEmpty();
    }

    public void post(Object event) {
        CopyOnWriteArrayList<Consumer<Object>> list = handlers.get(event.getClass());
        if (list == null || list.isEmpty()) {
            return;
        }
        for (Consumer<Object> handler : list) {
            try {
                handler.accept(event);
            } catch (Throwable t) {
                Log.error("Event handler failed for " + event.getClass().getSimpleName(), t);
            }
        }
    }
}
