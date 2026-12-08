package dev.heartbrokxn.skytop.core.bazaar;

import dev.heartbrokxn.skytop.core.util.Text;

import java.util.List;
import java.util.Optional;

/** Matches chat lines against a list of verified patterns. With no patterns it never matches. */
public final class OrderDetector {

    private final List<OrderPattern> patterns;

    public OrderDetector(List<OrderPattern> patterns) {
        this.patterns = List.copyOf(patterns);
    }

    public boolean active() {
        return !patterns.isEmpty();
    }

    public int patternCount() {
        return patterns.size();
    }

    public Optional<OrderEvent> detect(String rawLine) {
        if (patterns.isEmpty() || rawLine == null || rawLine.length() > 400) {
            return Optional.empty();
        }
        String line = Text.stripFormatting(rawLine).strip();
        for (OrderPattern p : patterns) {
            Optional<OrderEvent> e = p.match(line);
            if (e.isPresent()) {
                return e;
            }
        }
        return Optional.empty();
    }
}
