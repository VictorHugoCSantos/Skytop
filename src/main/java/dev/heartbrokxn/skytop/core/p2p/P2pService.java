package dev.heartbrokxn.skytop.core.p2p;

import java.util.List;

/**
 * Entry point for peer-to-peer features. In Skytop 1.1-beta this is only an interface and
 * {@link #unavailable()} is the single implementation: P2P is deliberately postponed to 1.1 so that it can get
 * a proper security review. Modules that want to use P2P later depend on this interface only, so the rest of
 * the architecture does not change when it arrives.
 */
public interface P2pService {

    /** False in 1.1-beta. */
    boolean isAvailable();

    /** Peers the player has explicitly approved, by fingerprint. */
    List<PeerIdentity> trustedPeers();

    static P2pService unavailable() {
        return new P2pService() {
            @Override
            public boolean isAvailable() {
                return false;
            }

            @Override
            public List<PeerIdentity> trustedPeers() {
                return List.of();
            }
        };
    }
}
