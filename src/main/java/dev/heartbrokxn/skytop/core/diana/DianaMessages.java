package dev.heartbrokxn.skytop.core.diana;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Recognises Diana chat lines (colour codes already removed). The formats come from the sample lines in the
 * reference mods' own tests (SkyHanni, SkyblockOverhaul); they were not captured in this project's own game
 * session. Anything that does not match is ignored, so a changed format only stops that one feature.
 */
public final class DianaMessages {

    private static final Pattern DUG = Pattern.compile(
            "^You (?:dug out a Griffin Burrow!|finished the Griffin burrow chain!) \\((\\d+)/(\\d+)\\)");
    private static final Pattern FINISHED = Pattern.compile("^You finished the Griffin burrow chain!");
    private static final Pattern MOB = Pattern.compile(
            "^(?:Oh|Uh oh|Yikes|Oi|Good Grief|Danger|Woah)! You dug out (?:a |an )?([A-Za-z][A-Za-z' -]{1,40})!$");
    private static final Pattern COINS = Pattern.compile("^Wow! You dug out ([\\d,.]+) coins!$");
    private static final Pattern TREASURE = Pattern.compile("^(?:RARE DROP|Wow)! You dug out (?:a |an )?(?!.*\\bcoins!$)(.{1,60})!$");
    private static final Pattern MOB_DROP = Pattern.compile(
            "^RARE DROP! (?!You dug out)(.{1,60}?)(?: \\(\\+([\\d,]+) \\S* ?Magic Find\\))?$");
    private static final Pattern ARROWS = Pattern.compile("^Follow the arrows to find the treasure!$");
    private static final Pattern INACTIVE = Pattern.compile("^The mythological ritual isn't active!$");

    private DianaMessages() {}

    public static Optional<DianaMessage> parse(String line) {
        if (line == null || line.length() > 300) {
            return Optional.empty();
        }
        String s = line.strip();
        Matcher m = DUG.matcher(s);
        if (m.find()) {
            try {
                int step = Integer.parseInt(m.group(1));
                int total = Integer.parseInt(m.group(2));
                if (step >= 1 && total >= 1 && step <= total && total <= 50) {
                    return Optional.of(new DianaMessage.BurrowDug(step, total, FINISHED.matcher(s).find()));
                }
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
            return Optional.empty();
        }
        m = MOB.matcher(s);
        if (m.matches()) {
            String name = m.group(1).strip();
            return Optional.of(new DianaMessage.MobSpawn(name, DianaCreature.byName(name).orElse(null)));
        }
        m = COINS.matcher(s);
        if (m.matches()) {
            try {
                double v = Double.parseDouble(m.group(1).replace(",", ""));
                if (v >= 0 && v < 1e12) {
                    return Optional.of(new DianaMessage.Coins((long) v));
                }
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
            return Optional.empty();
        }
        m = TREASURE.matcher(s);
        if (m.matches()) {
            return Optional.of(new DianaMessage.TreasureItem(m.group(1).strip()));
        }
        m = MOB_DROP.matcher(s);
        if (m.matches()) {
            int mf = 0;
            if (m.group(2) != null) {
                try {
                    mf = Integer.parseInt(m.group(2).replace(",", ""));
                } catch (NumberFormatException ignored) {
                    mf = 0;
                }
            }
            return Optional.of(new DianaMessage.MobDrop(m.group(1).strip(), mf));
        }
        if (ARROWS.matcher(s).matches()) {
            return Optional.of(new DianaMessage.FollowArrows());
        }
        if (INACTIVE.matcher(s).matches()) {
            return Optional.of(new DianaMessage.RitualInactive());
        }
        return Optional.empty();
    }
}
