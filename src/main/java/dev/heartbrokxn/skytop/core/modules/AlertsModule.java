package dev.heartbrokxn.skytop.core.modules;

import dev.heartbrokxn.skytop.core.event.Events;
import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.module.Module;
import dev.heartbrokxn.skytop.core.settings.IntSetting;
import dev.heartbrokxn.skytop.core.settings.StringListSetting;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Shows a notification when a chat line contains one of the user's keywords. */
public final class AlertsModule extends Module {

    public final StringListSetting keywords = setting(new StringListSetting("keywords", "Keywords",
            "A notification appears when a chat message contains one of these words.", 20, 40,
            s -> s.toLowerCase(Locale.ROOT), s -> s.length() >= 3));
    public final IntSetting cooldownSeconds = setting(new IntSetting("cooldownSeconds", "Cooldown",
            "Minimum time between two notifications for the same keyword.", 10, 1, 300, 1, "s"));

    private final Map<String, Long> lastShown = new HashMap<>();

    public AlertsModule() {
        super("alerts", "Chat alerts", "Notifications for chat keywords.", Category.NOTIFICATIONS, false);
    }

    @Override
    protected void onEnable() {
        listen(Events.ChatEvent.class, e -> {
            if (e.overlay() || keywords.get().isEmpty() || !shouldAct()) {
                return;
            }
            String text = e.text().toLowerCase(Locale.ROOT);
            long now = ctx().platform().nowMillis();
            for (String keyword : keywords.get()) {
                if (!text.contains(keyword)) {
                    continue;
                }
                Long last = lastShown.get(keyword);
                if (last != null && now - last < cooldownSeconds.value() * 1000L) {
                    continue;
                }
                lastShown.put(keyword, now);
                String shown = e.text().length() > 120 ? e.text().substring(0, 117) + "..." : e.text();
                ctx().notifications().info("Alert: " + keyword, shown);
                break;
            }
        });
    }

    @Override
    protected void onDisable() {
        lastShown.clear();
    }
}
