package com.bidglass.contract;

/**
 * Contract for objects that can be closed (auctions, sessions, etc.).
 * // CONCEPT [P2: Interface default method] — provides closeable contract with default guard
 */
public interface Closable {

    boolean hasEnded();

    /**
     * Close this object. Default implementation guards against double-close.
     */
    default void close() {
        if (hasEnded()) {
            throw new IllegalStateException("Already closed.");
        }
        performClose();
    }

    void performClose();
}
