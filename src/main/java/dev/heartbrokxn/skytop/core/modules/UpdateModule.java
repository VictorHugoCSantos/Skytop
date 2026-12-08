package dev.heartbrokxn.skytop.core.modules;

import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.log.Log;
import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.module.Module;
import dev.heartbrokxn.skytop.core.platform.PlatformApi;
import dev.heartbrokxn.skytop.core.update.ReleaseInfo;

import java.io.IOException;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * Looks for a newer Skytop release on GitHub. Off by default, because any request reveals your IP address
 * to GitHub. It only tells you that a release exists and links to it: nothing is downloaded or executed,
 * and the link opens in your browser when you click it.
 */
public final class UpdateModule extends Module {

    /** Where releases are published. Fixed in code on purpose: it cannot be redirected by editing the config. */
    public static final String RELEASES_URL = "https://api.github.com/repos/VictorHugoCSantos/Skytop/releases/latest";

    private volatile ReleaseInfo latest;
    private volatile String lastResult = "not checked yet";
    private volatile boolean lastCheckFailed;

    public UpdateModule() {
        super("updates", "Update check", "Tells you when a new Skytop release exists (opt-in, never installs anything).",
                Category.SECURITY, false);
    }

    @Override
    protected void onEnable() {
        ctx().scheduler().schedule(() -> {
            try {
                if (isEnabled()) {
                    check(true);
                }
            } catch (RuntimeException e) {
                Log.warn("Update check failed", e);
            }
        }, 20, TimeUnit.SECONDS);
    }

    public String lastResult() {
        return lastResult;
    }

    /** True when the last check could not be completed (network or parse problem), false otherwise. */
    public boolean lastCheckFailed() {
        return lastCheckFailed;
    }

    public Optional<ReleaseInfo> latest() {
        return Optional.ofNullable(latest);
    }

    /** Performs one check. Safe to call from any thread. Returns a one-line result for the player. */
    public String check(boolean notifyIfNewer) {
        lastCheckFailed = false;
        try {
            String body = ctx().http().getString(RELEASES_URL);
            Optional<ReleaseInfo> info = ReleaseInfo.parse(body);
            if (info.isEmpty()) {
                lastCheckFailed = true;
                lastResult = "The release information could not be read.";
                return lastResult;
            }
            latest = info.get();
            if (ReleaseInfo.isNewer(info.get().tag(), SkytopCore.VERSION)) {
                lastResult = "Version " + info.get().tag() + " is available.";
                if (notifyIfNewer) {
                    ctx().notifications().info("Skytop update", lastResult);
                    ctx().platform().sendClientMessage(PlatformApi.ChatLine.link(
                            "§6[Skytop]§r " + lastResult + " §aClick to open the release page §7(compare the "
                                    + "SHA-256 with the jar check in the Skytop menu (or /skytop verify) before installing).", info.get().pageUrl(), info.get().pageUrl()));
                }
            } else {
                lastResult = "You are up to date (" + SkytopCore.VERSION + ").";
            }
        } catch (IOException e) {
            lastCheckFailed = true;
            lastResult = "Could not reach GitHub.";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            lastCheckFailed = true;
            lastResult = "Interrupted.";
        }
        return lastResult;
    }
}
