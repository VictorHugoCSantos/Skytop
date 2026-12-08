package dev.heartbrokxn.skytop.core.bazaar;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One chat message format that has been checked against real game output. A pattern may only be added to
 * {@link OrderPatterns} together with a captured sample line; the unit test refuses patterns without one.
 * Named groups: {@code item} (required), {@code amount} and {@code coins} (optional, digits with commas).
 */
public record OrderPattern(String id, OrderEvent.Kind kind, Pattern regex, String sample) {

    public Optional<OrderEvent> match(String cleanLine) {
        Matcher m = regex.matcher(cleanLine);
        if (!m.matches()) {
            return Optional.empty();
        }
        try {
            String item = m.group("item").strip();
            return Optional.of(new OrderEvent(kind, item, number(m, "amount"), number(m, "coins")));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    private static long number(Matcher m, String group) {
        try {
            String v = m.group(group);
            return v == null ? 0 : (long) Double.parseDouble(v.replace(",", ""));
        } catch (IllegalArgumentException e) {
            return 0;
        }
    }
}
