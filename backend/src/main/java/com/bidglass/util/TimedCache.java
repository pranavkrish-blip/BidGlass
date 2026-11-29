package com.bidglass.util;

import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A simple time-based cache with TTL expiry.
 * // CONCEPT [P5: Generic class <K, V>] — parameterised on key and value types
 * // CONCEPT [P5: HashMap] — ConcurrentHashMap for thread-safe storage
 * // CONCEPT [P5: Iterator] — explicit Iterator with remove() for cache expiry
 */
public class TimedCache<K, V> {

    private final long ttlMillis;
    private final ConcurrentHashMap<K, Entry<V>> store = new ConcurrentHashMap<>();

    private record Entry<V>(V value, Instant expiresAt) {}

    public TimedCache(long ttlMillis) {
        this.ttlMillis = ttlMillis;
    }

    public void put(K key, V value) {
        store.put(key, new Entry<>(value, Instant.now().plusMillis(ttlMillis)));
    }

    public V get(K key) {
        Entry<V> entry = store.get(key);
        if (entry == null) return null;
        if (Instant.now().isAfter(entry.expiresAt())) {
            store.remove(key);
            return null;
        }
        return entry.value();
    }

    /**
     * Remove all expired entries.
     * // CONCEPT [P5: Iterator] — explicit Iterator loop with remove() for safe concurrent modification
     */
    public int evictExpired() {
        int removed = 0;
        Instant now = Instant.now();
        Iterator<Map.Entry<K, Entry<V>>> it = store.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<K, Entry<V>> mapEntry = it.next();
            if (now.isAfter(mapEntry.getValue().expiresAt())) {
                it.remove();
                removed++;
            }
        }
        return removed;
    }

    public int size() {
        return store.size();
    }

    public void clear() {
        store.clear();
    }
}
