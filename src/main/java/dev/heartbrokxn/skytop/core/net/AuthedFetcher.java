package dev.heartbrokxn.skytop.core.net;

import java.io.IOException;
import java.util.Map;

/** Download interface that can carry request headers (used for the personal Hypixel API key). */
@FunctionalInterface
public interface AuthedFetcher {

    byte[] fetch(String url, int maxBytes, Map<String, String> headers) throws IOException, InterruptedException;
}
