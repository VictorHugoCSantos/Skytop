package dev.heartbrokxn.skytop.core.skyblock;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Follows a Slayer quest by reading the chat lines Hypixel prints. Read-only: it never sends anything.
 *
 * <p>The patterns below are based on the public, long-stable wording of these messages. If Hypixel
 * changes the wording the tracker simply stops updating; it can never act on a wrong match because
 * it only counts and displays. Verify in game (see docs/BUILD_AND_TEST.md).
 */
public final class SlayerTracker {

    public enum State { IDLE, KILLING_MOBS, BOSS_ACTIVE }

    private static final Pattern STARTED = Pattern.compile("slayer quest started");
    private static final Pattern COMPLETE = Pattern.compile("slayer quest complete");
    private static final Pattern SLAIN = Pattern.compile("slayer boss slain");
    private static final Pattern FAILED = Pattern.compile("slayer quest failed|your slayer quest has been cancelled");
    private static final Pattern BOSS_SPAWNED = Pattern.compile("slay the boss|the boss has spawned");
    private static final Pattern XP_NEEDED = Pattern.compile("slay ([0-9][0-9,]*) combat xp worth of ([a-z ]+)");

    private State state = State.IDLE;
    private String bossType = "";
    private long xpNeeded;
    private long questStart;
    private long bossesKilled;
    private long failures;
    private long totalQuestMillis;
    private long lastQuestMillis;

    public State state() {
        return state;
    }

    public String bossType() {
        return bossType;
    }

    public long xpNeeded() {
        return xpNeeded;
    }

    public long bossesKilled() {
        return bossesKilled;
    }

    public long failures() {
        return failures;
    }

    public long lastQuestMillis() {
        return lastQuestMillis;
    }

    public long averageQuestMillis() {
        return bossesKilled == 0 ? 0 : totalQuestMillis / bossesKilled;
    }

    /** Elapsed time of the running quest, 0 when idle. */
    public long currentQuestMillis(long now) {
        return state == State.IDLE ? 0 : Math.max(0, now - questStart);
    }

    /** Bosses per hour over the average quest time, 0 when not enough data. */
    public double bossesPerHour() {
        long avg = averageQuestMillis();
        return avg <= 0 ? 0 : 3_600_000.0 / avg;
    }

    public void reset() {
        state = State.IDLE;
        bossType = "";
        xpNeeded = 0;
        questStart = 0;
        bossesKilled = 0;
        failures = 0;
        totalQuestMillis = 0;
        lastQuestMillis = 0;
    }

    /** Feed one chat line without formatting codes. */
    public void onChat(String rawText, long now) {
        if (rawText == null) {
            return;
        }
        String text = rawText.strip().toLowerCase(Locale.ROOT);
        if (text.isEmpty() || text.length() > 200) {
            return;
        }
        if (STARTED.matcher(text).find()) {
            state = State.KILLING_MOBS;
            questStart = now;
            bossType = "";
            xpNeeded = 0;
            return;
        }
        Matcher xp = XP_NEEDED.matcher(text);
        if (xp.find() && state != State.IDLE) {
            try {
                xpNeeded = Long.parseLong(xp.group(1).replace(",", ""));
            } catch (NumberFormatException ignored) {
                xpNeeded = 0;
            }
            bossType = xp.group(2).strip();
            return;
        }
        if (BOSS_SPAWNED.matcher(text).find() && state == State.KILLING_MOBS) {
            state = State.BOSS_ACTIVE;
            return;
        }
        if (COMPLETE.matcher(text).find() || SLAIN.matcher(text).find()) {
            if (state != State.IDLE) {
                lastQuestMillis = Math.max(0, now - questStart);
                totalQuestMillis += lastQuestMillis;
                bossesKilled++;
            }
            state = State.IDLE;
            return;
        }
        if (FAILED.matcher(text).find()) {
            if (state != State.IDLE) {
                failures++;
            }
            state = State.IDLE;
        }
    }
}
