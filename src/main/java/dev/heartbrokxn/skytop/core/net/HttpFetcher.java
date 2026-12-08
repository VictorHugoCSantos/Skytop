package dev.heartbrokxn.skytop.core.net;

import java.io.IOException;

/** Minimal download interface so network code can be tested without the network. */
@FunctionalInterface
public interface HttpFetcher {

    /** Downloads {@code url} and returns the body. Never returns more than {@code maxBytes}. */
    byte[] fetch(String url, int maxBytes) throws IOException, InterruptedException;
}
