package dev.heartbrokxn.skytop.core.p2p;

import java.io.IOException;
import java.util.function.Consumer;

/**
 * An authenticated, encrypted, message-oriented channel to one peer.
 *
 * <p>Design rules for the future implementation (see docs/P2P_DESIGN.md):
 * TLS 1.3 with mutual authentication and pinned peer keys, using the JDK's own TLS stack. No custom
 * cryptography, no protocol of our own below TLS, no fallback to weaker versions, no certificate-validation
 * bypass. Messages are size-limited and parsed defensively. Nothing from the Minecraft account is ever sent.
 */
public interface SecureChannel extends AutoCloseable {

    PeerIdentity remote();

    /** Sends one message. Fails instead of blocking forever. */
    void send(String type, byte[] body) throws IOException;

    void onMessage(Consumer<Message> handler);

    boolean isOpen();

    @Override
    void close();

    /** A received message. {@code type} is a short ASCII identifier; {@code body} is at most {@link #MAX_BODY} bytes. */
    record Message(String type, byte[] body) {}

    int MAX_BODY = 64 * 1024;
}
