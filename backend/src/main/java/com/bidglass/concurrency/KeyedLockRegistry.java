package com.bidglass.concurrency;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Provides per-key locks for fine-grained synchronization.
 * // CONCEPT [P5: Generic class <K>] — parameterised on key type so it works for any ID
 * // CONCEPT [P5: HashMap] — ConcurrentHashMap for thread-safe lock registry
 */
public class KeyedLockRegistry<K> {

    private final ConcurrentHashMap<K, Object> locks = new ConcurrentHashMap<>();

    /**
     * Get or create a lock object for the given key.
     * // CONCEPT [P4: Thread synchronization] — each key gets its own lock object for per-auction synchronization
     */
    public Object lockFor(K key) {
        return locks.computeIfAbsent(key, k -> new Object());
    }

    /**
     * Remove the lock for a key (e.g., when an auction is deleted).
     */
    public void remove(K key) {
        locks.remove(key);
    }

    public int size() {
        return locks.size();
    }
}
