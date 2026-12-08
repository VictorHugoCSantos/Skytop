package dev.heartbrokxn.skytop.core.event;

/** All events that travel through the {@link EventBus}. */
public final class Events {

    private Events() {}

    /** A chat or system message received by the client. {@code text} has no formatting codes. */
    public record ChatEvent(String text, boolean overlay) {}

    /** Posted once per client tick, only when something is subscribed. */
    public record TickEvent(long tick) {}

    /** The client joined or left a server. {@code host} is lower case, empty when unknown. */
    public record ConnectionEvent(boolean connected, String host) {}

    /** Configuration was (re)loaded from disk or reset. */
    public record ConfigReloadedEvent() {}
}
