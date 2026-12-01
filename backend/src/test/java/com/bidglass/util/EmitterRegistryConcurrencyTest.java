package com.bidglass.util;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class EmitterRegistryConcurrencyTest {

    @Test
    void concurrentAddsAndRemovesKeepCountsConsistentAndDropEmptyBucket() throws Exception {
        EmitterRegistry<Long, Integer> registry = new EmitterRegistry<>();
        int count = 100;
        var pool = Executors.newFixedThreadPool(12);
        try {
            CountDownLatch addStart = new CountDownLatch(1);
            List<Future<?>> adds = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                final int value = i;
                adds.add(pool.submit(() -> {
                    awaitQuietly(addStart);
                    registry.add(1L, value);
                }));
            }
            addStart.countDown();
            for (var future : adds) future.get(5, TimeUnit.SECONDS);
            assertEquals(count, registry.count(1L));
            assertEquals(count, registry.snapshot(1L).size());

            CountDownLatch removeStart = new CountDownLatch(1);
            List<Future<?>> removes = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                final int value = i;
                removes.add(pool.submit(() -> {
                    awaitQuietly(removeStart);
                    registry.remove(1L, value);
                }));
            }
            removeStart.countDown();
            for (var future : removes) future.get(5, TimeUnit.SECONDS);
            assertEquals(0, registry.count(1L));
            assertTrue(registry.snapshot(1L).isEmpty());
            assertEquals(1, registry.add(1L, 101));
            assertEquals(0, registry.remove(1L, 101));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void interleavedAddsRemovesCountsAndSnapshotsRemainConsistent() throws Exception {
        EmitterRegistry<Long, Integer> registry = new EmitterRegistry<>();
        int threadsPerRole = 4;
        int itemsPerAdder = 150;
        int preSeeded = 200;
        for (int i = 0; i < preSeeded; i++) {
            registry.add(1L, i);
        }

        ConcurrentLinkedQueue<Integer> removable = new ConcurrentLinkedQueue<>();
        for (int i = 0; i < preSeeded; i++) {
            removable.add(i);
        }

        CyclicBarrier barrier = new CyclicBarrier(threadsPerRole * 3);
        var pool = Executors.newFixedThreadPool(threadsPerRole * 3);
        try {
            List<Future<?>> futures = new ArrayList<>();
            Set<Integer> expectedSurviving = ConcurrentHashMap.newKeySet();

            for (int t = 0; t < threadsPerRole; t++) {
                final int offset = 10_000 + t * itemsPerAdder;
                futures.add(pool.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    for (int i = 0; i < itemsPerAdder; i++) {
                        int val = offset + i;
                        registry.add(1L, val);
                        if (i % 2 == 0) {
                            removable.add(val);
                        } else {
                            expectedSurviving.add(val);
                        }
                    }
                    return null;
                }));
            }

            for (int t = 0; t < threadsPerRole; t++) {
                futures.add(pool.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    int emptyPolls = 0;
                    while (emptyPolls < 50) {
                        Integer val = removable.poll();
                        if (val == null) {
                            emptyPolls++;
                            Thread.onSpinWait();
                        } else {
                            emptyPolls = 0;
                            registry.remove(1L, val);
                        }
                    }
                    return null;
                }));
            }

            for (int t = 0; t < threadsPerRole; t++) {
                futures.add(pool.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    for (int i = 0; i < 200; i++) {
                        int c = registry.count(1L);
                        List<Integer> snap = registry.snapshot(1L);
                        assertTrue(c >= 0);
                        assertFalse(snap.contains(null));
                    }
                    return null;
                }));
            }

            for (var future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }

            // Drain any remaining removable items after adders completed.
            Integer leftover;
            while ((leftover = removable.poll()) != null) {
                registry.remove(1L, leftover);
            }

            List<Integer> finalSnapshot = registry.snapshot(1L);
            assertEquals(expectedSurviving.size(), registry.count(1L));
            assertEquals(expectedSurviving, new HashSet<>(finalSnapshot));

            for (Integer survivor : expectedSurviving) {
                registry.remove(1L, survivor);
            }
            assertEquals(0, registry.count(1L));
            assertTrue(registry.snapshot(1L).isEmpty());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void simultaneousLastElementRemovalAndNewAdditionNeverDropsAddedEntry() throws Exception {
        EmitterRegistry<Long, Integer> registry = new EmitterRegistry<>();
        var pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 300; round++) {
                final int oldVal = round * 2;
                final int newVal = round * 2 + 1;
                registry.add(77L, oldVal);

                CyclicBarrier barrier = new CyclicBarrier(2);
                Future<?> remover = pool.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    registry.remove(77L, oldVal);
                    return null;
                });
                Future<?> adder = pool.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    registry.add(77L, newVal);
                    return null;
                });

                remover.get(5, TimeUnit.SECONDS);
                adder.get(5, TimeUnit.SECONDS);

                List<Integer> snapshot = registry.snapshot(77L);
                assertEquals(1, registry.count(77L), "round " + round + " count mismatch");
                assertEquals(List.of(newVal), snapshot, "round " + round + " lost concurrent add during bucket drop");
                assertEquals(0, registry.remove(77L, newVal));
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            assertTrue(latch.await(5, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
    }
}
