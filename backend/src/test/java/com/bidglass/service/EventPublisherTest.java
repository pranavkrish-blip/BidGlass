package com.bidglass.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class EventPublisherTest {

    private ScheduledThreadPoolExecutor scheduler;
    private ThreadPoolExecutor deliveryExecutor;
    private LinkedBlockingQueue<RecordingEmitter> emitters;
    private EventPublisher publisher;

    @BeforeEach
    void setUp() {
        scheduler = new ScheduledThreadPoolExecutor(2);
        deliveryExecutor = new ThreadPoolExecutor(
                4,
                4,
                60L,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(128),
                new ThreadPoolExecutor.AbortPolicy()
        );
        emitters = new LinkedBlockingQueue<>();
        publisher = new EventPublisher(scheduler, deliveryExecutor, () -> {
            RecordingEmitter emitter = new RecordingEmitter();
            emitters.add(emitter);
            return emitter;
        }, 25L);
    }

    @AfterEach
    void tearDown() {
        publisher.stopHeartbeats();
        scheduler.shutdownNow();
        deliveryExecutor.shutdownNow();
    }

    @Test
    void sendsPeriodicCommentHeartbeat() throws Exception {
        RecordingEmitter emitter = (RecordingEmitter) publisher.subscribeActivity();
        assertTrue(emitter.awaitKeepaliveCount(1, 3, TimeUnit.SECONDS), "expected real keepalive heartbeat");
        assertTrue(emitter.events.stream().anyMatch(e -> eventData(e).contains("CONNECTED") || eventData(e).contains("connected=true")));
        assertTrue(emitter.events.stream().anyMatch(e -> eventData(e).contains("keepalive")));
    }

    @Test
    void timeoutCleanupIsIdempotentAndUpdatesViewerCount() {
        EventPublisher manualPublisher = createManualPublisher();
        RecordingEmitter first = (RecordingEmitter) manualPublisher.subscribeAuction(7L);
        RecordingEmitter second = (RecordingEmitter) manualPublisher.subscribeAuction(7L);
        int secondSendsBeforeTimeout = second.events.size();

        first.timeout.run();
        int firstSendsAfterTimeout = first.events.size();
        assertTrue(hasViewerCount(second.events, 1), "remaining viewer count should be broadcast");
        assertEquals(Integer.valueOf(1), lastViewerCount(second.events));
        int secondSendsAfterTimeout = second.events.size();

        first.completion.run();
        first.error.accept(new IOException("late disconnect callback"));
        assertEquals(firstSendsAfterTimeout, first.events.size(), "timed-out emitter must not receive more events");
        assertEquals(secondSendsAfterTimeout, second.events.size(), "duplicate callbacks must not rebroadcast cleanup");
        assertEquals(secondSendsBeforeTimeout + 1, secondSendsAfterTimeout);
        manualPublisher.stopHeartbeats();
    }

    @Test
    void simultaneousDuplicateCleanupCallbacksInvokeCleanupOnce() throws Exception {
        EventPublisher manualPublisher = createManualPublisher();
        RecordingEmitter first = (RecordingEmitter) manualPublisher.subscribeAuction(17L);
        RecordingEmitter second = (RecordingEmitter) manualPublisher.subscribeAuction(17L);
        int secondBefore = second.events.size();

        int threads = 6;
        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<?>> futures = new ArrayList<>();
            futures.add(pool.submit(() -> { await(startGate); first.timeout.run(); return null; }));
            futures.add(pool.submit(() -> { await(startGate); first.completion.run(); return null; }));
            futures.add(pool.submit(() -> { await(startGate); first.error.accept(new IOException("disconnect-1")); return null; }));
            futures.add(pool.submit(() -> { await(startGate); first.error.accept(new IOException("disconnect-2")); return null; }));
            futures.add(pool.submit(() -> { await(startGate); first.timeout.run(); return null; }));
            futures.add(pool.submit(() -> { await(startGate); first.completion.run(); return null; }));
            startGate.countDown();
            for (Future<?> f : futures) f.get(5, TimeUnit.SECONDS);

            assertEquals(secondBefore + 1, second.events.size(), "cleanup broadcast must run exactly once");
            assertEquals(Integer.valueOf(1), lastViewerCount(second.events));
            assertEquals(1, manualPublisher.auctionViewerCount(17L));
            assertEquals(1, manualPublisher.activeEmitterCount());
        } finally {
            pool.shutdownNow();
            manualPublisher.stopHeartbeats();
        }
    }

    @Test
    void completionAndErrorCallbacksRemoveEmitters() throws Exception {
        RecordingEmitter completed = (RecordingEmitter) publisher.subscribeUser(10L);
        completed.completion.run();
        int completedSends = completed.events.size();

        RecordingEmitter disconnected = (RecordingEmitter) publisher.subscribeUser(11L);
        disconnected.error.accept(new IOException("client disconnected"));
        int disconnectedSends = disconnected.events.size();

        Thread.sleep(100L);
        assertEquals(completedSends, completed.events.size());
        assertEquals(disconnectedSends, disconnected.events.size());
        assertEquals(0, publisher.activeEmitterCount());
    }

    @Test
    void failedSendRetiresEmitterAndCancelsFutureHeartbeats() throws Exception {
        RecordingEmitter emitter = (RecordingEmitter) publisher.subscribeAuction(8L);
        RecordingEmitter remaining = (RecordingEmitter) publisher.subscribeAuction(8L);
        emitter.failNextSend = true;

        publisher.publishClosed(8L, null, BigDecimal.ZERO);
        int sendsAfterFailure = emitter.events.size();
        assertTrue(emitter.completed);
        assertEquals(Integer.valueOf(1), lastViewerCount(remaining.events));

        assertTrue(remaining.awaitKeepaliveCount(2, 3, TimeUnit.SECONDS), "remaining emitter should still receive heartbeats");
        assertEquals(sendsAfterFailure, emitter.events.size(), "retired emitter must receive no further heartbeats");
    }

    @Test
    void staleRegistrationOrderDoesNotRegressViewerCount() throws Exception {
        RecordingEmitter emitterA = new RecordingEmitter();
        RecordingEmitter emitterB = new RecordingEmitter();
        CountDownLatch aInsideConnected = new CountDownLatch(1);
        CountDownLatch releaseA = new CountDownLatch(1);
        emitterA.blockFirstSend(aInsideConnected, releaseA);

        LinkedBlockingQueue<RecordingEmitter> queue = new LinkedBlockingQueue<>(List.of(emitterA, emitterB));
        EventPublisher controlledPublisher = new EventPublisher(scheduler, deliveryExecutor, queue::poll, 60_000L);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<SseEmitter> futureA = pool.submit(() -> controlledPublisher.subscribeAuction(55L));
            assertTrue(aInsideConnected.await(3, TimeUnit.SECONDS), "A should pause during CONNECTED send");

            // B joins and finishes while A is still paused in CONNECTED send.
            Future<SseEmitter> futureB = pool.submit(() -> controlledPublisher.subscribeAuction(55L));
            futureB.get(3, TimeUnit.SECONDS);

            // Release A; A must not overwrite B's viewer count 2 with a stale 1.
            releaseA.countDown();
            futureA.get(3, TimeUnit.SECONDS);

            assertTrue(eventName(emitterA.events.get(0)).contains("CONNECTED"), "CONNECTED must arrive before VIEWERS");
            assertEquals(Integer.valueOf(2), lastViewerCount(emitterA.events), "A must end at final viewer count 2");
            assertEquals(Integer.valueOf(2), lastViewerCount(emitterB.events), "B must not regress from 2 to 1");
        } finally {
            releaseA.countDown();
            pool.shutdownNow();
            controlledPublisher.stopHeartbeats();
        }
    }

    @Test
    void concurrentAuctionConnectionsAreAllRegisteredAndReceiveFinalViewerCountWithoutRegression() throws Exception {
        int connectionCount = 24;
        CountDownLatch startGate = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<SseEmitter>> futures = new ArrayList<>();
            for (int i = 0; i < connectionCount; i++) {
                futures.add(pool.submit(() -> {
                    await(startGate);
                    return publisher.subscribeAuction(99L);
                }));
            }
            startGate.countDown();
            for (var future : futures) future.get(5, TimeUnit.SECONDS);

            assertEquals(connectionCount, emitters.size());
            assertEquals(connectionCount, publisher.auctionViewerCount(99L));
            for (RecordingEmitter emitter : emitters) {
                assertTrue(emitter.events.stream().anyMatch(event -> eventName(event).contains("CONNECTED")));
                assertEquals(Integer.valueOf(connectionCount), lastViewerCount(emitter.events),
                        "final viewer count on every emitter must equal total concurrent connections");
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void simultaneousAuctionRegistrationAndDisconnectionConvergesToExactRemainingCount() throws Exception {
        int initialCount = 12;
        int newRegistrations = 12;
        int newDisconnects = 6;
        List<RecordingEmitter> initialEmitters = new ArrayList<>();
        for (int i = 0; i < initialCount; i++) {
            initialEmitters.add((RecordingEmitter) publisher.subscribeAuction(101L));
        }

        CountDownLatch startGate = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(initialCount + newRegistrations);
        List<RecordingEmitter> survivors = new CopyOnWriteArrayList<>();
        try {
            List<Future<?>> ops = new ArrayList<>();
            // Half the threads disconnect existing emitters simultaneously...
            for (int i = 0; i < initialCount; i++) {
                final RecordingEmitter existing = initialEmitters.get(i);
                final boolean useTimeout = (i % 2 == 0);
                ops.add(pool.submit(() -> {
                    await(startGate);
                    if (useTimeout) {
                        existing.timeout.run();
                    } else {
                        existing.error.accept(new IOException("concurrent client drop"));
                    }
                    return null;
                }));
            }
            // ...while the other half concurrently register new emitters (some of which also disconnect).
            for (int i = 0; i < newRegistrations; i++) {
                final boolean disconnectAfter = i < newDisconnects;
                ops.add(pool.submit(() -> {
                    await(startGate);
                    RecordingEmitter emitter = (RecordingEmitter) publisher.subscribeAuction(101L);
                    if (disconnectAfter) {
                        emitter.timeout.run();
                    } else {
                        survivors.add(emitter);
                    }
                    return null;
                }));
            }
            startGate.countDown();
            for (Future<?> op : ops) op.get(5, TimeUnit.SECONDS);

            int expectedSurvivors = newRegistrations - newDisconnects;
            assertEquals(expectedSurvivors, publisher.auctionViewerCount(101L));
            assertEquals(expectedSurvivors, publisher.activeEmitterCount());
            assertEquals(expectedSurvivors, survivors.size());
            for (RecordingEmitter survivor : survivors) {
                assertTrue(eventName(survivor.events.get(0)).contains("CONNECTED"),
                        "CONNECTED must precede VIEWERS even under simultaneous churn");
                assertEquals(Integer.valueOf(expectedSurvivors), lastViewerCount(survivor.events),
                        "surviving emitter must converge to exact remaining viewer count without stale regression");
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void slowOrBlockedHeartbeatClientDoesNotStarveOtherConnections() throws Exception {
        RecordingEmitter slow1 = new RecordingEmitter();
        RecordingEmitter slow2 = new RecordingEmitter();
        RecordingEmitter fast1 = new RecordingEmitter();
        RecordingEmitter fast2 = new RecordingEmitter();

        CountDownLatch bothSlowBlocked = new CountDownLatch(2);
        CountDownLatch releaseSlow = new CountDownLatch(1);
        AtomicInteger slow1KeepaliveCalls = new AtomicInteger();
        AtomicInteger slow2KeepaliveCalls = new AtomicInteger();
        slow1.blockKeepalives(bothSlowBlocked, releaseSlow, slow1KeepaliveCalls);
        slow2.blockKeepalives(bothSlowBlocked, releaseSlow, slow2KeepaliveCalls);

        LinkedBlockingQueue<RecordingEmitter> queue = new LinkedBlockingQueue<>(List.of(slow1, slow2, fast1, fast2));
        EventPublisher isolatedPublisher = new EventPublisher(scheduler, deliveryExecutor, queue::poll, 20L);
        try {
            isolatedPublisher.subscribeActivity();
            isolatedPublisher.subscribeActivity();
            isolatedPublisher.subscribeActivity();
            isolatedPublisher.subscribeActivity();

            assertTrue(bothSlowBlocked.await(3, TimeUnit.SECONDS), "both slow clients should enter blocked keepalive send");

            // While slow1 and slow2 remain blocked (occupying 2 delivery threads), healthy emitters still get heartbeats.
            assertTrue(fast1.awaitKeepaliveCount(3, 3, TimeUnit.SECONDS), "fast1 must keep receiving heartbeats while slow clients block");
            assertTrue(fast2.awaitKeepaliveCount(3, 3, TimeUnit.SECONDS), "fast2 must keep receiving heartbeats while slow clients block");

            // Blocked clients must not stack duplicate heartbeat tasks while already in flight.
            assertEquals(1, slow1KeepaliveCalls.get());
            assertEquals(1, slow2KeepaliveCalls.get());
        } finally {
            releaseSlow.countDown();
            isolatedPublisher.stopHeartbeats();
        }
    }

    @Test
    void overloadedDeliveryQueueSafelyRetiresRejectedEmitter() throws Exception {
        ThreadPoolExecutor saturatedExecutor = new ThreadPoolExecutor(
                1,
                1,
                60L,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(1),
                new ThreadPoolExecutor.AbortPolicy()
        );
        RecordingEmitter workerOccupier = new RecordingEmitter();
        RecordingEmitter queueOccupier = new RecordingEmitter();
        RecordingEmitter overflowed = new RecordingEmitter();

        CountDownLatch workerBlocked = new CountDownLatch(1);
        CountDownLatch releaseWorkers = new CountDownLatch(1);
        workerOccupier.blockKeepalives(workerBlocked, releaseWorkers, new AtomicInteger());
        queueOccupier.blockKeepalives(new CountDownLatch(1), releaseWorkers, new AtomicInteger());

        LinkedBlockingQueue<RecordingEmitter> queue = new LinkedBlockingQueue<>(List.of(workerOccupier, queueOccupier, overflowed));
        ScheduledThreadPoolExecutor fastScheduler = new ScheduledThreadPoolExecutor(2);
        EventPublisher saturatedPublisher = new EventPublisher(fastScheduler, saturatedExecutor, queue::poll, 20L);
        try {
            saturatedPublisher.subscribeAuction(77L); // occupies 1 worker thread
            assertTrue(workerBlocked.await(3, TimeUnit.SECONDS), "first emitter must occupy the single delivery thread");

            saturatedPublisher.subscribeAuction(77L); // fills the 1-slot queue
            saturatedPublisher.subscribeAuction(77L); // next tick overflows queue -> RejectedExecutionException

            assertTrue(overflowed.awaitCompleted(3, TimeUnit.SECONDS), "rejected emitter must be retired cleanly");
            releaseWorkers.countDown();

            // Wait for queued tasks to finish after releasing latch.
            saturatedPublisher.stopHeartbeats();
            assertEquals(0, saturatedPublisher.auctionViewerCount(77L));
            assertEquals(0, saturatedPublisher.activeEmitterCount());
        } finally {
            releaseWorkers.countDown();
            saturatedPublisher.stopHeartbeats();
            fastScheduler.shutdownNow();
            saturatedExecutor.shutdownNow();
        }
    }

    @Test
    void shutdownCancelsAllHeartbeatTasksRetiresEmittersAndHandlesRejectedSubscriptions() throws Exception {
        RecordingEmitter auctionEmitter = (RecordingEmitter) publisher.subscribeAuction(33L);
        RecordingEmitter userEmitter = (RecordingEmitter) publisher.subscribeUser(44L);
        RecordingEmitter activityEmitter = (RecordingEmitter) publisher.subscribeActivity();

        assertEquals(3, publisher.activeEmitterCount());
        assertEquals(1, publisher.auctionViewerCount(33L));

        publisher.stopHeartbeats();
        scheduler.purge();

        assertTrue(auctionEmitter.completed);
        assertTrue(userEmitter.completed);
        assertTrue(activityEmitter.completed);
        assertEquals(0, publisher.activeEmitterCount());
        assertEquals(0, publisher.auctionViewerCount(33L));
        assertTrue(scheduler.getQueue().isEmpty(), "all scheduled heartbeat tasks must be cancelled");

        // Subscribing after shutdown / scheduler shutdown must retire safely without leaks or uncaught exceptions.
        scheduler.shutdown();
        RecordingEmitter lateEmitter = (RecordingEmitter) publisher.subscribeAuction(33L);
        assertTrue(lateEmitter.completed);
        assertEquals(0, publisher.activeEmitterCount());
        assertEquals(0, publisher.auctionViewerCount(33L));
    }

    private EventPublisher createManualPublisher() {
        ScheduledExecutorService noopScheduler = new ScheduledThreadPoolExecutor(1);
        return new EventPublisher(noopScheduler, deliveryExecutor, RecordingEmitter::new, 60_000L) {
            @Override
            void stopHeartbeats() {
                super.stopHeartbeats();
                noopScheduler.shutdownNow();
            }
        };
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(5, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
    }

    private static boolean hasViewerCount(List<SseEmitter.SseEventBuilder> events, int expected) {
        return events.stream().anyMatch(event -> eventData(event).contains("viewers=" + expected));
    }

    private static Integer lastViewerCount(List<SseEmitter.SseEventBuilder> events) {
        Integer last = null;
        for (SseEmitter.SseEventBuilder event : events) {
            String rendered = eventData(event);
            int idx = rendered.indexOf("viewers=");
            if (idx >= 0) {
                int start = idx + "viewers=".length();
                int end = start;
                while (end < rendered.length() && Character.isDigit(rendered.charAt(end))) {
                    end++;
                }
                last = Integer.parseInt(rendered.substring(start, end));
            }
        }
        return last;
    }

    private static String eventName(SseEmitter.SseEventBuilder event) {
        return eventData(event);
    }

    private static String eventData(SseEmitter.SseEventBuilder event) {
        return event.build().stream().map(part -> String.valueOf(part.getData()))
                .reduce("", (left, right) -> left + "\n" + right);
    }

    private static final class RecordingEmitter extends SseEmitter {
        private final List<SseEventBuilder> events = new CopyOnWriteArrayList<>();
        private final CountDownLatch completedLatch = new CountDownLatch(1);
        private volatile Runnable completion;
        private volatile Runnable timeout;
        private volatile Consumer<Throwable> error;
        private volatile boolean failNextSend;
        private volatile boolean completed;

        private CountDownLatch firstSendEntered;
        private CountDownLatch firstSendRelease;
        private final AtomicInteger sendCount = new AtomicInteger();

        private CountDownLatch keepaliveEntered;
        private CountDownLatch keepaliveRelease;
        private AtomicInteger keepaliveAttemptCounter;

        RecordingEmitter() { super(30 * 60 * 1000L); }

        void blockFirstSend(CountDownLatch entered, CountDownLatch release) {
            this.firstSendEntered = entered;
            this.firstSendRelease = release;
        }

        void blockKeepalives(CountDownLatch entered, CountDownLatch release, AtomicInteger attemptCounter) {
            this.keepaliveEntered = entered;
            this.keepaliveRelease = release;
            this.keepaliveAttemptCounter = attemptCounter;
        }

        boolean awaitKeepaliveCount(int targetCount, long timeoutVal, TimeUnit unit) throws InterruptedException {
            long deadline = System.nanoTime() + unit.toNanos(timeoutVal);
            while (System.nanoTime() < deadline) {
                long keepalives = events.stream().filter(e -> eventData(e).contains("keepalive")).count();
                if (keepalives >= targetCount) {
                    return true;
                }
                Thread.sleep(10L);
            }
            return false;
        }

        boolean awaitCompleted(long timeoutVal, TimeUnit unit) throws InterruptedException {
            return completedLatch.await(timeoutVal, unit);
        }

        @Override
        public void send(SseEventBuilder builder) throws IOException {
            if (sendCount.getAndIncrement() == 0 && firstSendEntered != null) {
                firstSendEntered.countDown();
                try {
                    firstSendRelease.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            if (eventData(builder).contains("keepalive") && keepaliveEntered != null) {
                keepaliveAttemptCounter.incrementAndGet();
                keepaliveEntered.countDown();
                try {
                    keepaliveRelease.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            if (failNextSend) {
                failNextSend = false;
                throw new IOException("simulated client disconnect");
            }
            events.add(builder);
        }

        @Override public void onCompletion(Runnable callback) { completion = callback; }
        @Override public void onTimeout(Runnable callback) { timeout = callback; }
        @Override public void onError(Consumer<Throwable> callback) { error = callback; }

        @Override
        public void complete() {
            completed = true;
            completedLatch.countDown();
        }
    }
}
