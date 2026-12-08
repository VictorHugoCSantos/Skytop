package dev.heartbrokxn.skytop.core.module;

import dev.heartbrokxn.skytop.core.cache.CacheStore;
import dev.heartbrokxn.skytop.core.event.EventBus;
import dev.heartbrokxn.skytop.core.items.ItemService;
import dev.heartbrokxn.skytop.core.net.HttpFetcher;
import dev.heartbrokxn.skytop.core.net.SecureHttp;
import dev.heartbrokxn.skytop.core.notify.NotificationCenter;
import dev.heartbrokxn.skytop.core.platform.PlatformApi;

import java.util.concurrent.ScheduledExecutorService;

/** The services a module may use. Deliberately small: no access to credentials, files or raw networking. */
public interface ModuleContext {

    EventBus events();

    PlatformApi platform();

    NotificationCenter notifications();

    /** HTTPS-only client restricted to the hosts Skytop documents in PRIVACY.md. */
    SecureHttp http();

    /** Persistent cache for downloaded data (separate from settings). */
    CacheStore cache();

    /** Download access for data resources; the same allowlisted HTTPS client unless a test replaces it. */
    HttpFetcher fetcher();

    /** The shared SkyBlock item list. */
    ItemService items();

    /** Latest Bazaar prices (empty while the Bazaar module is off or has not downloaded yet). */
    dev.heartbrokxn.skytop.core.skyblock.BazaarData bazaar();

    /** Shared background pool. Daemon threads, so it never keeps the game from closing. */
    ScheduledExecutorService scheduler();

    /** Persists configuration shortly after a change. */
    void requestSave();

    /** Master switch: false means "do nothing unless connected to Hypixel". */
    boolean requireHypixel();
}
