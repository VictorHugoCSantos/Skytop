package dev.heartbrokxn.skytop.core.modules;

import dev.heartbrokxn.skytop.core.log.Log;
import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.module.Module;
import dev.heartbrokxn.skytop.core.settings.BooleanSetting;
import dev.heartbrokxn.skytop.core.settings.IntSetting;

/** General settings of Skytop. Always on; it only holds switches that other parts read. */
public final class CoreModule extends Module {

    public final BooleanSetting hypixelOnly = setting(new BooleanSetting("hypixelOnly", "Hypixel only",
            "SkyBlock features only act while you are connected to Hypixel.", true));
    public final BooleanSetting hudVisible = setting(new BooleanSetting("hudVisible", "Show HUD",
            "Master switch for every Skytop HUD element.", true));
    public final BooleanSetting toasts = setting(new BooleanSetting("toasts", "On-screen notifications",
            "Show Skytop notifications as small pop-ups.", true));
    public final IntSetting toastSeconds = setting(new IntSetting("toastSeconds", "Notification time",
            "How long a pop-up stays visible.", 6, 2, 30, 1, "s"));
    public final IntSetting itemRefreshHours = setting(new IntSetting("itemRefreshHours", "Item data refresh",
            "How old the saved item list may get before it is downloaded again (about 4 MB).", 24, 6, 168, 6, "h"));
    public final BooleanSetting itemAutoUpdate = setting(new BooleanSetting("itemAutoUpdate", "Update item data automatically",
            "Download the item list in the background when it is outdated. Only used while the item browser or "
                    + "item validation is on; otherwise nothing is downloaded.", true));
    public final BooleanSetting debug = setting(new BooleanSetting("debug", "Debug logging",
            "Writes extra detail to the game log. Credentials are always redacted.", false));

    public CoreModule() {
        super("core", "Core", "General Skytop settings.", Category.GENERAL, true, true);
    }

    @Override
    protected void onEnable() {
        apply();
        toasts.onChange(v -> apply());
        toastSeconds.onChange(v -> apply());
        debug.onChange(v -> apply());
    }

    /** Pushes the settings into the services that depend on them. */
    public void apply() {
        Log.setDebug(debug.on());
        ctx().notifications().configure(toasts.on(), toastSeconds.value() * 1000L);
    }
}
