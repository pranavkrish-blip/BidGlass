package com.bidglass.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TimedCacheTest {
    @Test
    void returnsValueBeforeTtl() {
        TimedCache<String, Integer> cache = new TimedCache<>(1_000);
        cache.put("bids", 3);
        assertEquals(3, cache.get("bids"));
    }

    @Test
    void returnsNullForMissingKey() {
        assertNull(new TimedCache<String, Integer>(1_000).get("missing"));
    }

    @Test
    void expiredValueIsNotReturned() throws InterruptedException {
        TimedCache<String, Integer> cache = new TimedCache<>(1);
        cache.put("expired", 1);
        Thread.sleep(10);
        assertNull(cache.get("expired"));
    }

    @Test
    void evictionRemovesExpiredEntries() throws InterruptedException {
        TimedCache<String, Integer> cache = new TimedCache<>(1);
        cache.put("expired", 1);
        Thread.sleep(10);
        assertEquals(1, cache.evictExpired());
        assertEquals(0, cache.size());
    }

    @Test
    void overwriteAndClearKeepSizeConsistent() {
        TimedCache<String, Integer> cache = new TimedCache<>(1_000);
        cache.put("key", 1);
        cache.put("key", 2);
        assertEquals(1, cache.size());
        assertEquals(2, cache.get("key"));
        cache.clear();
        assertEquals(0, cache.size());
    }
}
