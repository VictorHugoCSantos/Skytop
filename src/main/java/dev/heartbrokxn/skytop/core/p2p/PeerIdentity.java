package dev.heartbrokxn.skytop.core.p2p;

/**
 * Who is on the other end of a {@link SecureChannel}. A peer is identified by the SHA-256 fingerprint of its
 * long-term public key, never by an account name, token or IP address. Planned for Skytop 1.1; no implementation
 * exists in 1.1-beta.
 */
public interface PeerIdentity {

    /** Lower-case hex SHA-256 of the peer's public key. */
    String fingerprint();

    /** Name the local player gave this peer. Display only, never used for trust decisions. */
    String nickname();
}
