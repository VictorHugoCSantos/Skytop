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

    /**
     * A particle spawned in the world. {@code type} is the particle's registry name without namespace
     * (for example {@code enchant}). Nothing in the current build posts this event: the game exposes no hook
     * for it without a mixin, which Skytop does not ship yet.
     */
    public record ParticleEvent(String type, double x, double y, double z, float dx, float dy, float dz,
                                float speed, int count) {}
}
