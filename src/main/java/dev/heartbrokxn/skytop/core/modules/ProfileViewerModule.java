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
 * Backs {@code /pv <player>}. Skytop 1.2-beta does not download SkyBlock profile data itself, because
 * Hypixel's profile API needs a personal API key that Skytop does not ask for or store. Instead the
 * command prints a clickable link to a public profile website; nothing is fetched until the player
 * clicks it, and the click opens the player's own browser.
 */
public final class ProfileViewerModule extends Module {

    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{1,16}");

    public final ChoiceSetting site = setting(new ChoiceSetting("site", "Profile website",
            "Website that /pv links to.", "SkyCrypt", List.of("SkyCrypt", "Plancke")));

    public final BooleanSetting takeOverPv = setting(new BooleanSetting("takeOverPv", "Register /pv",
            "Registers /pv as a Skytop command. Off by default because Hypixel has its own /pv command, "
                    + "which a client command would hide. /skytop pv <player> always works. Needs a game restart.",
            false));

    public ProfileViewerModule() {
        super("profileviewer", "Profile viewer", "/pv <player> opens a public profile page.",
                Category.SKYBLOCK, false);
    }

    public static boolean isValidUsername(String name) {
        return name != null && USERNAME.matcher(name).matches();
    }

    /** Builds the line shown in chat, or {@code null} for an invalid name. */
    public PlatformApi.ChatLine linkFor(String name) {
        if (!isValidUsername(name)) {
            return null;
        }
        String url = site.get().equals("Plancke")
                ? "https://plancke.io/hypixel/player/stats/" + name
                : "https://sky.shiiyu.moe/stats/" + name;
        return PlatformApi.ChatLine.link("§aClick to open " + name.toLowerCase(Locale.ROOT) + "'s profile on "
                + site.get() + " §7(opens your browser)", url, url);
    }
}
