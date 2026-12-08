package dev.heartbrokxn.skytop.core.profile;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.heartbrokxn.skytop.core.cache.CacheStore;
import dev.heartbrokxn.skytop.core.cache.CachedResource;
import dev.heartbrokxn.skytop.core.log.Log;
import dev.heartbrokxn.skytop.core.log.Redactor;
import dev.heartbrokxn.skytop.core.net.AuthedFetcher;
import dev.heartbrokxn.skytop.core.net.HttpFetcher;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Profiles;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

/**
 * Loads one player's SkyBlock profiles for the in-game viewer.
 * Player name to UUID: Mojang's public lookup (no login). Profiles: Hypixel with the user's own API key.
 * Nothing about the Minecraft session is read. Results live in memory only.
 */
public final class ProfileService {

    public static final String MOJANG_URL = "https://api.mojang.com/users/profiles/minecraft/";
    public static final String PROFILES_URL = "https://api.hypixel.net/v2/skyblock/profiles?uuid=";
    public static final String SKILLS_URL = "https://api.hypixel.net/v2/resources/skyblock/skills";

    static final long PROFILE_TTL_MS = 5 * 60_000L;
    static final long MIN_RELOAD_MS = 10_000L;
    static final long UUID_TTL_MS = 60 * 60_000L;
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final Pattern UUID_HEX = Pattern.compile("[0-9a-fA-F]{32}");

    public enum Phase { IDLE, LOADING, READY, ERROR }

    /** Everything the screen draws. Immutable; replaced as a whole. */
    public record View(Phase phase, String message, String name, String uuid, Profiles profiles, LevelTables levels,
                       long loadedAt) {
        static View idle() {
            return new View(Phase.IDLE, "", "", "", null, LevelTables.empty(), 0);
        }
    }

    private record CachedUuid(String uuid, String name, long at) {}

    private record CachedProfiles(Profiles profiles, long at) {}

    private final ApiKeyStore keys;
    private final HttpFetcher plain;
    private final AuthedFetcher authed;
    private final ScheduledExecutorService scheduler;
    private final LongSupplier clock;
    private final CachedResource<LevelTables> skillsResource;
    private final Map<String, CachedUuid> uuids = new ConcurrentHashMap<>();
    private final Map<String, CachedProfiles> profiles = new ConcurrentHashMap<>();
    private final AtomicBoolean busy = new AtomicBoolean();
    private volatile View view = View.idle();
    private volatile long lastRequestAt;

    public ProfileService(Path configDir, CacheStore cache, HttpFetcher plain, AuthedFetcher authed,
                          ScheduledExecutorService scheduler, LongSupplier clock) {
        this.keys = new ApiKeyStore(configDir);
        this.plain = plain;
        this.authed = authed;
        this.scheduler = scheduler;
        this.clock = clock;
        this.skillsResource = new CachedResource<>("pv-skills", SKILLS_URL, 24 * 3_600_000L, 512 * 1024, cache, plain,
                LevelTables::parseSkillsResource, clock);
    }

    public ApiKeyStore keys() {
        return keys;
    }

    public View view() {
        return view;
    }

    public boolean busy() {
        return busy.get();
    }

    public static boolean isValidName(String name) {
        return name != null && USERNAME.matcher(name).matches();
    }

    /** Starts loading {@code name}; {@code force} ignores the 5-minute memory cache (not the 10 s spacing). */
    public void load(String name, boolean force, Runnable onDone) {
        if (!isValidName(name)) {
            view = new View(Phase.ERROR, "Invalid player name.", name == null ? "" : name, "", null, view.levels(), 0);
            return;
        }
        if (keys.get().isEmpty()) {
            view = new View(Phase.ERROR, "NO_KEY", name, "", null, view.levels(), 0);
            return;
        }
        if (!busy.compareAndSet(false, true)) {
            return;
        }
        View previous = view;
        boolean sameAsShown = previous.phase() == Phase.READY && previous.name().equalsIgnoreCase(name);
        view = new View(Phase.LOADING, "", name, sameAsShown ? previous.uuid() : "",
                sameAsShown ? previous.profiles() : null, previous.levels(), previous.loadedAt());
        scheduler.execute(() -> {
            try {
                view = run(name, force);
            } catch (RuntimeException e) {
                Log.warn("Profile viewer failed: " + e.getClass().getSimpleName());
                view = new View(Phase.ERROR, "Unexpected error while loading the profile.", name, "", null,
                        view.levels(), 0);
            } finally {
                busy.set(false);
                if (onDone != null) {
                    onDone.run();
                }
            }
        });
    }

    public void reset() {
        view = View.idle();
    }

    private View run(String name, boolean force) {
        long now = clock.getAsLong();
        LevelTables tables = skillsResource.get(false, false).value().orElse(LevelTables.empty());
        String lower = name.toLowerCase(Locale.ROOT);
        if (force && now - lastRequestAt < MIN_RELOAD_MS) {
            force = false;
        }
        CachedProfiles hit = null;
        CachedUuid id = uuids.get(lower);
        if (id != null && now - id.at() < UUID_TTL_MS) {
            hit = profiles.get(id.uuid());
        } else {
            id = null;
        }
        if (!force && hit != null && now - hit.at() < PROFILE_TTL_MS) {
            return new View(Phase.READY, "", id.name(), id.uuid(), hit.profiles(), tables, hit.at());
        }
        lastRequestAt = now;
        try {
            if (id == null) {
                id = resolve(name, now);
                uuids.put(lower, id);
            }
            String key = keys.get().orElse(null);
            if (key == null) {
                return new View(Phase.ERROR, "NO_KEY", name, "", null, tables, 0);
            }
            byte[] body = authed.fetch(PROFILES_URL + id.uuid(), 4 * 1024 * 1024, Map.of("API-Key", key));
            Profiles parsed = ProfileParser.parse(new String(body, StandardCharsets.UTF_8), id.uuid());
            profiles.put(id.uuid(), new CachedProfiles(parsed, now));
            if (parsed.profiles().isEmpty()) {
                return new View(Phase.ERROR, "This player has no SkyBlock profile.", id.name(), id.uuid(), null, tables, 0);
            }
            return new View(Phase.READY, "", id.name(), id.uuid(), parsed, tables, now);
        } catch (PlayerNotFound e) {
            return new View(Phase.ERROR, "Player \"" + name + "\" was not found.", name, "", null, tables, 0);
        } catch (IOException e) {
            return new View(Phase.ERROR, describe(e), name, id == null ? "" : id.uuid(), null, tables, 0);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new View(Phase.ERROR, "Interrupted.", name, "", null, tables, 0);
        } catch (IllegalArgumentException e) {
            return new View(Phase.ERROR, Redactor.redact(e.getMessage()), name, id == null ? "" : id.uuid(), null, tables, 0);
        }
    }

    private static final class PlayerNotFound extends IOException {
        private static final long serialVersionUID = 1L;
    }

    private CachedUuid resolve(String name, long now) throws IOException, InterruptedException {
        byte[] body;
        try {
            body = plain.fetch(MOJANG_URL + name, 4096);
        } catch (IOException e) {
            String m = e.getMessage() == null ? "" : e.getMessage();
            if (m.contains("404") || m.contains("204")) {
                throw new PlayerNotFound();
            }
            throw e;
        }
        try {
            JsonObject o = JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
            String id = o.get("id").getAsString();
            if (!UUID_HEX.matcher(id).matches()) {
                throw new IOException("Mojang sent an unexpected id.");
            }
            return new CachedUuid(id.toLowerCase(Locale.ROOT), o.get("name").getAsString(), now);
        } catch (RuntimeException e) {
            throw new IOException("Mojang sent an unexpected answer.");
        }
    }

    static String describe(IOException e) {
        String m = e.getMessage() == null ? "" : e.getMessage();
        if (m.contains("HTTP 403")) {
            return "Hypixel refused the API key (403). Check or replace the key.";
        }
        if (m.contains("HTTP 429")) {
            return "Hypixel rate limit reached (429). Wait a minute and try again.";
        }
        if (m.contains("HTTP 5")) {
            return "Hypixel is having problems (" + m + "). Try again later.";
        }
        if (m.contains("HTTP 4")) {
            return "Request refused (" + m + ").";
        }
        return "Could not reach the server.";
    }
}
