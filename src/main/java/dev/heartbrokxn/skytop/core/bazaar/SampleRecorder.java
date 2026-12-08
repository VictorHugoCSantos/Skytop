package dev.heartbrokxn.skytop.core.bazaar;

import dev.heartbrokxn.skytop.core.cache.CacheStore;
import dev.heartbrokxn.skytop.core.util.Text;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

/**
 * Optional local recorder of chat lines that mention the Bazaar, so real message formats can be collected
 * and reviewed by the user. Lines are kept in a small capped file in Skytop's cache folder and are never
 * sent anywhere. Only lines that contain the word "Bazaar" are kept; everything else in chat is ignored.
 */
public final class SampleRecorder {

    public static final String CACHE_NAME = "bazaar-chat-samples";
    public static final int MAX_LINES = 100;
    private static final int MAX_LINE_LENGTH = 300;

    private final CacheStore store;
    private final Deque<String> lines = new ArrayDeque<>();

    public SampleRecorder(CacheStore store) {
        this.store = store;
        Optional<CacheStore.Entry> saved = store.read(CACHE_NAME);
        if (saved.isPresent()) {
            for (String l : saved.get().text().split("\n")) {
                if (!l.isBlank() && lines.size() < MAX_LINES) {
                    lines.add(l);
                }
            }
        }
    }

    /** @return true when the line was kept */
    public synchronized boolean offer(String rawLine) {
        if (rawLine == null) {
            return false;
        }
        String line = Text.stripFormatting(rawLine).replace('\n', ' ').replace('\r', ' ').strip();
        if (line.isEmpty() || !line.toLowerCase(java.util.Locale.ROOT).contains("bazaar")) {
            return false;
        }
        if (line.length() > MAX_LINE_LENGTH) {
            line = line.substring(0, MAX_LINE_LENGTH);
        }
        if (line.equals(lines.peekLast())) {
            return false;
        }
        lines.addLast(line);
        while (lines.size() > MAX_LINES) {
            lines.removeFirst();
        }
        persist();
        return true;
    }

    public synchronized List<String> lines() {
        return List.copyOf(lines);
    }

    public synchronized void clear() {
        lines.clear();
        store.delete(CACHE_NAME);
    }

    private void persist() {
        try {
            store.write(CACHE_NAME, String.join("\n", lines).getBytes(StandardCharsets.UTF_8), "local-recorder");
        } catch (IOException e) {
            // best effort: samples stay in memory for this session
        }
    }
}
