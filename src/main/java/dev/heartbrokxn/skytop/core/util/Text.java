package dev.heartbrokxn.skytop.core.util;

import java.util.Locale;
import java.util.regex.Pattern;

/** String helpers shared by all modules. No Minecraft dependency. */
public final class Text {

    private static final Pattern FORMATTING = Pattern.compile("§[0-9a-fk-orA-FK-OR]");

    private Text() {}

    /** Removes legacy section-sign formatting codes ({@code §a}, {@code §l}, ...). */
    public static String stripFormatting(String s) {
        return s == null ? "" : FORMATTING.matcher(s).replaceAll("");
    }

    public static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    /** Rounds and saturates to the int range, so huge values become MAX/MIN instead of wrapping around. */
    public static int toIntSaturated(double value) {
        if (Double.isNaN(value)) {
            return 0;
        }
        long rounded = Math.round(value);
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, rounded));
    }

    /** {@code 1234567.8 -> "1.23M"}. Used for coin amounts. */
    public static String compactNumber(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return "?";
        }
        double abs = Math.abs(value);
        if (abs < 1_000) {
            return trimZeros(String.format(Locale.ROOT, "%.1f", value));
        }
        String[] suffix = {"K", "M", "B", "T"};
        double scaled = value;
        int idx = -1;
        while (Math.abs(scaled) >= 1_000 && idx < suffix.length - 1) {
            scaled /= 1_000;
            idx++;
        }
        return trimZeros(String.format(Locale.ROOT, "%.2f", scaled)) + suffix[idx];
    }

    private static String trimZeros(String s) {
        if (s.indexOf('.') < 0) {
            return s;
        }
        int end = s.length();
        while (end > 0 && s.charAt(end - 1) == '0') {
            end--;
        }
        if (end > 0 && s.charAt(end - 1) == '.') {
            end--;
        }
        return s.substring(0, end);
    }

    /** {@code 83_000 -> "1:23"}, {@code 3_723_000 -> "1:02:03"}. */
    public static String duration(long millis) {
        long totalSeconds = Math.max(0, millis) / 1000;
        long h = totalSeconds / 3600;
        long m = (totalSeconds % 3600) / 60;
        long s = totalSeconds % 60;
        if (h > 0) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s);
        }
        return String.format(Locale.ROOT, "%d:%02d", m, s);
    }

    /** {@code ENCHANTED_DIAMOND_BLOCK -> "Enchanted Diamond Block"}. */
    public static String titleFromId(String id) {
        if (id == null || id.isEmpty()) {
            return "";
        }
        String[] parts = id.toLowerCase(Locale.ROOT).replace(':', '_').split("_+");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
    }

    /** Parses numbers such as {@code "1,234"}; returns {@code -1} when the text is not a number. */
    public static long parseLongLenient(String s) {
        if (s == null) {
            return -1;
        }
        String cleaned = s.replace(",", "").trim();
        if (cleaned.isEmpty() || cleaned.length() > 18) {
            return -1;
        }
        for (int i = 0; i < cleaned.length(); i++) {
            if (!Character.isDigit(cleaned.charAt(i))) {
                return -1;
            }
        }
        return Long.parseLong(cleaned);
    }

    /**
     * Parses numbers like {@code 1500}, {@code 1.5k}, {@code 2m}, {@code 3.2b}. Returns NaN when invalid.
     * No exponent notation, no signs and no separators are accepted.
     */
    public static double parseCompact(String raw) {
        if (raw == null) {
            return Double.NaN;
        }
        String s = raw.strip().toLowerCase(Locale.ROOT);
        if (s.isEmpty() || s.length() > 24) {
            return Double.NaN;
        }
        double mult = 1;
        char last = s.charAt(s.length() - 1);
        if (last == 'k' || last == 'm' || last == 'b' || last == 't') {
            mult = last == 'k' ? 1e3 : last == 'm' ? 1e6 : last == 'b' ? 1e9 : 1e12;
            s = s.substring(0, s.length() - 1);
        }
        if (!s.matches("[0-9]+(\\.[0-9]+)?")) {
            return Double.NaN;
        }
        try {
            return Double.parseDouble(s) * mult;
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }
}
