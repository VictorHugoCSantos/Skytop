package dev.heartbrokxn.skytop.core.modules;

import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.module.Module;
import dev.heartbrokxn.skytop.core.platform.PlatformApi;
import dev.heartbrokxn.skytop.core.settings.BooleanSetting;
import dev.heartbrokxn.skytop.core.settings.ChoiceSetting;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Settings and link helpers around the profile viewer. The viewer itself is {@code ProfileService} plus the
 * in-game screen; it needs the player's own Hypixel API key. This module only keeps the website used by the
 * optional "open in browser" button and the {@code /pv} registration switch. It does nothing in the background.
 */
public final class ProfileViewerModule extends Module {

    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{1,16}");

    public final ChoiceSetting site = setting(new ChoiceSetting("site", "Profile website",
            "Website that /pv links to.", "SkyCrypt", List.of("SkyCrypt", "Plancke")));

    public final BooleanSetting takeOverPv = setting(new BooleanSetting("takeOverPv", "Register /pv",
            "Registers /pv <player> as a Skytop command that opens the in-game profile viewer. Turn it off if another "
                    + "mod already provides /pv. /skytop pv <player> and /st pv <player> always work. Needs a game restart.",
            true));

    public ProfileViewerModule() {
        super("profileviewer", "Profile viewer", "/pv <player> opens the in-game profile viewer.",
                Category.SKYBLOCK, false);
    }

    public static boolean isValidUsername(String name) {
        return name != null && USERNAME.matcher(name).matches();
    }

    /** The public profile address for a name, or {@code null} for an invalid name. Always https on a fixed host. */
    public String urlFor(String name) {
        if (!isValidUsername(name)) {
            return null;
        }
        return site.get().equals("Plancke")
                ? "https://plancke.io/hypixel/player/stats/" + name
                : "https://sky.shiiyu.moe/stats/" + name;
    }

    /** Builds the line shown in chat, or {@code null} for an invalid name. */
    public PlatformApi.ChatLine linkFor(String name) {
        String url = urlFor(name);
        if (url == null) {
            return null;
        }
        return PlatformApi.ChatLine.link("§aClick to open " + name.toLowerCase(Locale.ROOT) + "'s profile on "
                + site.get() + " §7(opens your browser)", url, url);
    }
}
