package dev.heartbrokxn.skytop.core.modules;

import dev.heartbrokxn.skytop.core.event.Events;
import dev.heartbrokxn.skytop.core.hud.HudAnchor;
import dev.heartbrokxn.skytop.core.hud.HudElementSpec;
import dev.heartbrokxn.skytop.core.hud.HudElementState;
import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.module.Module;
import dev.heartbrokxn.skytop.core.settings.BooleanSetting;
import dev.heartbrokxn.skytop.core.skyblock.SlayerTracker;
import dev.heartbrokxn.skytop.core.util.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Slayer quest statistics, read from chat. Display only. */
public final class SlayerModule extends Module {

    public final BooleanSetting notifyOnKill = setting(new BooleanSetting("notifyOnKill", "Notify on boss kill",
            "Shows a notification with the quest time when a Slayer boss is slain.", true));
    public final BooleanSetting showStats = setting(new BooleanSetting("showStats", "Show session stats",
            "Show bosses killed, average time and bosses per hour.", true));

    private final SlayerTracker tracker = new SlayerTracker();

    public SlayerModule() {
        super("slayer", "Slayer", "Tracks Slayer quests and boss kills.", Category.SKYBLOCK, false);
    }

    public SlayerTracker tracker() {
        return tracker;
    }

    @Override
    protected void onEnable() {
        listen(Events.ChatEvent.class, e -> {
            if (!shouldAct() || e.overlay()) {
                return;
            }
            long before = tracker.bossesKilled();
            tracker.onChat(e.text(), ctx().platform().nowMillis());
            if (notifyOnKill.on() && tracker.bossesKilled() > before) {
                ctx().notifications().success("Slayer",
                        "Boss slain in " + Text.duration(tracker.lastQuestMillis()) + ".");
            }
        });
    }

    @Override
    public List<HudElementSpec> hudElements() {
        return List.of(new HudElementSpec("slayer", "Slayer tracker",
                HudElementState.at(HudAnchor.MIDDLE_LEFT, 4, 0), this::hudLines,
                List.of("Slayer: killing mobs", "Quest time: 2:14", "Bosses: 5  avg 3:02  (19.8/h)"),
                this::isEnabled));
    }

    private List<String> hudLines() {
        if (tracker.state() == SlayerTracker.State.IDLE && tracker.bossesKilled() == 0 && tracker.failures() == 0) {
            return List.of();
        }
        List<String> lines = new ArrayList<>();
        long now = ctx().platform().nowMillis();
        String status = switch (tracker.state()) {
            case IDLE -> "idle";
            case KILLING_MOBS -> "killing mobs";
            case BOSS_ACTIVE -> "§cboss!";
        };
        lines.add("§6Slayer§r: " + status);
        if (tracker.state() != SlayerTracker.State.IDLE) {
            String type = tracker.bossType().isEmpty() ? "" : " §7(" + Text.titleFromId(tracker.bossType().replace(' ', '_')) + ")";
            lines.add("Quest time: " + Text.duration(tracker.currentQuestMillis(now)) + type);
        }
        if (showStats.on() && tracker.bossesKilled() > 0) {
            lines.add(String.format(Locale.ROOT, "Bosses: %d  avg %s  (%.1f/h)", tracker.bossesKilled(),
                    Text.duration(tracker.averageQuestMillis()), tracker.bossesPerHour()));
        }
        return lines;
    }
}
