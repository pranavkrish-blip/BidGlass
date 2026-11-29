package com.bidglass.util;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe per-key connection registry backed by HashSet.
 * // CONCEPT [P5: Generic class <K, V>] — generic registry parameterized by key K and listener type V
 * // CONCEPT [P5: HashSet vs TreeSet] — HashSet stores unique active connections per key with O(1) add/remove
 */
public class EmitterRegistry<K, V> {

    private final ConcurrentHashMap<K, Set<V>> buckets = new ConcurrentHashMap<>();

    public int add(K key, V value) {
        Set<V> set = buckets.computeIfAbsent(key, ignored -> new HashSet<>());
        synchronized (set) {
            set.add(value);
            return set.size();
        }
    }

    public int remove(K key, V value) {
        Set<V> set = buckets.get(key);
        if (set == null) {
            return 0;
        }
        synchronized (set) {
            set.remove(value);
            return set.size();
        }
    }

    public int count(K key) {
        Set<V> set = buckets.get(key);
        if (set == null) {
            return 0;
        }
        synchronized (set) {
            return set.size();
        }
    }

    public List<V> snapshot(K key) {
        Set<V> set = buckets.get(key);
        if (set == null) {
            return List.of();
        }
        synchronized (set) {
            return new ArrayList<>(set);
        }
    }
}
