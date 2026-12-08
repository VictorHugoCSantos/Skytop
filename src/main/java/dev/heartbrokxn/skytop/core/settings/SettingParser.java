package dev.heartbrokxn.skytop.core.settings;

import java.util.List;
import java.util.Locale;

/** Text front-end for settings, used by {@code /skytop set}. Pure Java so it can be unit-tested. */
public final class SettingParser {

    private SettingParser() {}

    /** Applies {@code raw} to the setting. Returns {@code null} on success, otherwise a message for the player. */
    public static String apply(Setting<?> setting, String raw) {
        String text = raw == null ? "" : raw.strip();
        if (setting instanceof BooleanSetting b) {
            switch (text.toLowerCase(Locale.ROOT)) {
                case "true", "on", "yes", "1" -> b.set(true);
                case "false", "off", "no", "0" -> b.set(false);
                case "toggle" -> b.toggle();
                default -> {
                    return "Use true, false or toggle.";
                }
            }
            return null;
        }
        if (setting instanceof IntSetting i) {
            int value;
            try {
                value = Integer.parseInt(text);
            } catch (NumberFormatException e) {
                return "Use a whole number between " + i.min() + " and " + i.max() + ".";
            }
            if (value < i.min() || value > i.max()) {
                return "Use a number between " + i.min() + " and " + i.max() + ".";
            }
            i.set(value);
            return null;
        }
        if (setting instanceof ChoiceSetting c) {
            for (String choice : c.choices()) {
                if (choice.equalsIgnoreCase(text)) {
                    c.set(choice);
                    return null;
                }
            }
            return "Choose one of: " + String.join(", ", c.choices()) + ".";
        }
        if (setting instanceof ColorSetting c) {
            Integer parsed = ColorSetting.parse(text);
            if (parsed == null) {
                return "Use a color like #FFAA00.";
            }
            c.set(parsed);
            return null;
        }
        if (setting instanceof StringSetting s) {
            if (!s.accepts(text)) {
                return "That value is not accepted.";
            }
            s.set(text);
            return null;
        }
        if (setting instanceof StringListSetting) {
            return "This is a list. Use /skytop list <module> <setting> add|remove <value>.";
        }
        return "Unsupported setting type.";
    }

    /** Short human-readable current value. */
    public static String display(Setting<?> setting) {
        if (setting instanceof ColorSetting c) {
            return ColorSetting.format(c.get());
        }
        if (setting instanceof IntSetting i) {
            return i.value() + i.unit();
        }
        if (setting instanceof StringListSetting l) {
            List<String> items = l.get();
            return items.isEmpty() ? "(empty)" : String.join(", ", items);
        }
        Object value = setting.get();
        return value == null ? "" : String.valueOf(value);
    }

    /** What values the setting accepts, for help output. */
    public static String hint(Setting<?> setting) {
        return switch (setting.kind()) {
            case BOOLEAN -> "true | false";
            case INT -> {
                IntSetting i = (IntSetting) setting;
                yield i.min() + ".." + i.max() + i.unit();
            }
            case CHOICE -> String.join(" | ", ((ChoiceSetting) setting).choices());
            case COLOR -> "#RRGGBB";
            case STRING -> "text";
            case STRING_LIST -> "list (add/remove)";
        };
    }
}
