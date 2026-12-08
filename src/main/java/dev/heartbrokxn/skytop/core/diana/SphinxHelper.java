package dev.heartbrokxn.skytop.core.diana;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tells you the answer to a Sphinx question. It only reads chat and says the answer; it never answers for you.
 * The question list is the one kept in SkyHanni's public data repository (MIT) and may be outdated; an unknown
 * question is simply not answered.
 */
public final class SphinxHelper {

    private static final Map<String, String> ANSWERS = Map.ofEntries(
            Map.entry("how do you obtain the dark purple dye?", "Dark Auction"),
            Map.entry("how many floors are there in the catacombs?", "7"),
            Map.entry("what does junker joel collect?", "Junk"),
            Map.entry("what is the first type of slayer maddox offers?", "Zombie"),
            Map.entry("what item do you use to kill pests?", "Vacuum"),
            Map.entry("what type of mob is exclusive to the fishing festival?", "Shark"),
            Map.entry("where is the titanoboa found?", "Backwater Bayou"),
            Map.entry("where is trevor the trapper found?", "Mushroom Desert"),
            Map.entry("which item rarity comes after mythic?", "Divine"),
            Map.entry("which of these is not a pet?", "Slime"),
            Map.entry("which of these is not a type of gemstone?", "Prismite"),
            Map.entry("which type of gemstone has the lowest breaking power?", "Ruby"),
            Map.entry("who helps you apply rod parts?", "Roddy"),
            Map.entry("who owns the gold essence shop?", "Marigold"),
            Map.entry("who runs the chocolate factory?", "Hoppity"));

    private static final Pattern OPTION = Pattern.compile("^\\s*([ABC])\\)\\s*(.{1,60}?)\\s*$");

    private String pendingAnswer;

    public static int knownQuestions() {
        return ANSWERS.size();
    }

    /** Feed every chat line; returns text to show when the correct option has been identified. */
    public synchronized Optional<String> onChat(String line) {
        if (line == null || line.length() > 200) {
            return Optional.empty();
        }
        String key = line.strip().toLowerCase(Locale.ROOT);
        String answer = ANSWERS.get(key);
        if (answer != null) {
            pendingAnswer = answer;
            return Optional.empty();
        }
        if (pendingAnswer == null) {
            return Optional.empty();
        }
        Matcher m = OPTION.matcher(line);
        if (m.matches() && m.group(2).equalsIgnoreCase(pendingAnswer)) {
            String text = "Sphinx answer: " + m.group(1) + ") " + pendingAnswer;
            pendingAnswer = null;
            return Optional.of(text);
        }
        return Optional.empty();
    }

    public synchronized void reset() {
        pendingAnswer = null;
    }
}
