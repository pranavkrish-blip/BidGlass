package com.bidglass.service;

import com.bidglass.dto.ActivityEvent;
import com.bidglass.dto.AuctionDtos.NotificationResponse;
import com.bidglass.util.EmitterRegistry;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * Central Server-Sent Events (SSE) hub for live auction updates, viewer counts, and user notifications.
 * // CONCEPT [P5: LinkedList / Deque] — bounded Deque keeps the most recent platform activity feed
 */
@Service
public class EventPublisher {

    private static final long SSE_TIMEOUT_MS = 30 * 60 * 1000L; // 30 min
    private static final long HEARTBEAT_INTERVAL_MS = 20_000L;
    private static final int MAX_RECENT_EVENTS = 50;

    private final EmitterRegistry<Long, SseEmitter> auctionEmitters = new EmitterRegistry<>();
    private final EmitterRegistry<Long, SseEmitter> userEmitters = new EmitterRegistry<>();
    private final CopyOnWriteArrayList<SseEmitter> activityEmitters = new CopyOnWriteArrayList<>();
    private final Map<SseEmitter, EmitterEntry> emitters = new ConcurrentHashMap<>();
    private final Map<Long, ViewerBroadcastState> viewerStates = new ConcurrentHashMap<>();
    private final ScheduledExecutorService heartbeatScheduler;
    private final ExecutorService heartbeatExecutor;
    private final Supplier<SseEmitter> emitterFactory;
    private final long heartbeatIntervalMs;
    private final AtomicBoolean shuttingDown = new AtomicBoolean();

    // CONCEPT [P5: LinkedList / Deque] — LinkedList used as a bounded double-ended queue (addFirst/removeLast)
    private final Deque<ActivityEvent> recentActivityFeed = new LinkedList<>();

    @Autowired
    public EventPublisher(
            @Qualifier("sseHeartbeatScheduler") ScheduledExecutorService heartbeatScheduler,
            @Qualifier("sseHeartbeatExecutor") ExecutorService heartbeatExecutor
    ) {
        this(heartbeatScheduler, heartbeatExecutor, () -> new SseEmitter(SSE_TIMEOUT_MS), HEARTBEAT_INTERVAL_MS);
    }

    EventPublisher(
            ScheduledExecutorService heartbeatScheduler,
            ExecutorService heartbeatExecutor,
            Supplier<SseEmitter> emitterFactory
    ) {
        this(heartbeatScheduler, heartbeatExecutor, emitterFactory, HEARTBEAT_INTERVAL_MS);
    }

    EventPublisher(
            ScheduledExecutorService heartbeatScheduler,
            ExecutorService heartbeatExecutor,
            Supplier<SseEmitter> emitterFactory,
            long heartbeatIntervalMs
    ) {
        this.heartbeatScheduler = heartbeatScheduler;
        this.heartbeatExecutor = heartbeatExecutor;
        this.emitterFactory = emitterFactory;
        this.heartbeatIntervalMs = heartbeatIntervalMs;
    }

    public SseEmitter subscribeAuction(Long auctionId) {
        SseEmitter emitter = emitterFactory.get();
        auctionEmitters.add(auctionId, emitter);
        EmitterEntry entry = registerEmitter(emitter, () -> {
            auctionEmitters.remove(auctionId, emitter);
            broadcastCurrentViewerCount(auctionId);
        });

        int initialCount = auctionEmitters.count(auctionId);
        sendEvent(emitter, SseEmitter.event().name("CONNECTED").data(Map.of("auctionId", auctionId, "viewers", initialCount)));
        if (entry.markReadyIfActive()) {
            broadcastCurrentViewerCount(auctionId);
        }
        return emitter;
    }

    public SseEmitter subscribeUser(Long userId) {
        SseEmitter emitter = emitterFactory.get();
        userEmitters.add(userId, emitter);
        registerEmitter(emitter, () -> userEmitters.remove(userId, emitter));
        sendEvent(emitter, SseEmitter.event().name("CONNECTED").data(Map.of("userId", userId)));
        return emitter;
    }

    public SseEmitter subscribeActivity() {
        SseEmitter emitter = emitterFactory.get();
        activityEmitters.add(emitter);
        registerEmitter(emitter, () -> activityEmitters.remove(emitter));
        sendEvent(emitter, SseEmitter.event().name("CONNECTED").data(Map.of("connected", true)));
        return emitter;
    }

    private EmitterEntry registerEmitter(SseEmitter emitter, Runnable channelCleanup) {
        EmitterEntry entry = new EmitterEntry(emitter, channelCleanup);
        emitters.put(emitter, entry);

        Runnable cleanup = () -> cleanupEntry(entry);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(error -> cleanup.run());

        if (shuttingDown.get()) {
            retireEmitter(emitter);
            return entry;
        }

        try {
            ScheduledFuture<?> heartbeat = heartbeatScheduler.scheduleAtFixedRate(
                    () -> dispatchHeartbeat(entry),
                    heartbeatIntervalMs,
                    heartbeatIntervalMs,
                    TimeUnit.MILLISECONDS
            );
            if (!entry.attachHeartbeat(heartbeat)) {
                heartbeat.cancel(false);
            } else if (shuttingDown.get()) {
                retireEmitter(emitter);
            }
        } catch (RejectedExecutionException ex) {
            retireEmitter(emitter);
        }
        return entry;
    }

    private void dispatchHeartbeat(EmitterEntry entry) {
        if (shuttingDown.get() || !entry.isActive()) {
            return;
        }
        if (!entry.heartbeatInFlight.compareAndSet(false, true)) {
            // Avoid queuing duplicate heartbeats while an earlier send for this emitter is still blocked.
            return;
        }
        if (shuttingDown.get() || !entry.isActive()) {
            entry.heartbeatInFlight.set(false);
            return;
        }
        try {
            heartbeatExecutor.execute(() -> deliverHeartbeat(entry));
        } catch (RejectedExecutionException ex) {
            entry.heartbeatInFlight.set(false);
            retireEmitter(entry.emitter);
        }
    }

    private void deliverHeartbeat(EmitterEntry entry) {
        try {
            if (shuttingDown.get() || !entry.isActive()) {
                return;
            }
            sendEvent(entry.emitter, SseEmitter.event().comment("keepalive"));
        } finally {
            entry.heartbeatInFlight.set(false);
        }
    }

    private void sendEvent(SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        EmitterEntry entry = emitters.get(emitter);
        if (entry == null || !entry.isActive()) {
            return;
        }
        try {
            emitter.send(event);
        } catch (IOException | RuntimeException ex) {
            retireEmitter(emitter);
        }
    }

    private void retireEmitter(SseEmitter emitter) {
        EmitterEntry entry = emitters.get(emitter);
        if (entry != null) {
            cleanupEntry(entry);
        }
        try {
            emitter.complete();
        } catch (RuntimeException ignored) {
            // A disconnect or timeout may already have completed the async response.
        }
    }

    private void cleanupEntry(EmitterEntry entry) {
        ScheduledFuture<?> heartbeat = entry.markRetiredAndDetachTask();
        if (heartbeat == SENTINEL_ALREADY_RETIRED) {
            return;
        }
        if (heartbeat != null) {
            heartbeat.cancel(false);
        }
        emitters.remove(entry.emitter, entry);
        entry.channelCleanup.run();
    }

    @PreDestroy
    void stopHeartbeats() {
        if (!shuttingDown.compareAndSet(false, true)) {
            return;
        }
        for (EmitterEntry entry : List.copyOf(emitters.values())) {
            retireEmitter(entry.emitter);
        }
        viewerStates.clear();
    }

    int activeEmitterCount() {
        return emitters.size();
    }

    int auctionViewerCount(Long auctionId) {
        return auctionEmitters.count(auctionId);
    }

    public void publishBidPlaced(Long auctionId, String auctionTitle, BigDecimal currentPrice, long bidCount, Long highestBidderId, String bidderName, Instant placedAt, boolean visible) {
        Map<String, Object> payload = Map.of(
                "auctionId", auctionId,
                "currentPrice", currentPrice,
                "bidCount", bidCount,
                "highestBidderId", visible && highestBidderId != null ? highestBidderId : 0L,
                "bidderName", visible && bidderName != null ? bidderName : "Sealed bidder",
                "placedAt", placedAt.toString()
        );
        sendToAuction(auctionId, "BID_PLACED", payload);
        String message = visible
                ? maskName(bidderName) + " bid ₹" + currentPrice.toPlainString() + " on " + auctionTitle
                : "A sealed bid was submitted on " + auctionTitle;
        recordActivity("BID_PLACED", message, auctionId);
    }

    public void publishExtended(Long auctionId, Instant newEndTime) {
        sendToAuction(auctionId, "EXTENDED", Map.of(
                "auctionId", auctionId,
                "endTime", newEndTime.toString()
        ));
        recordActivity("EXTENDED", "An auction was extended to allow another bid", auctionId);
    }

    public void publishClosed(Long auctionId, Long winnerId, BigDecimal finalPrice) {
        sendToAuction(auctionId, "CLOSED", Map.of(
                "auctionId", auctionId,
                "winnerId", winnerId != null ? winnerId : 0L,
                "finalPrice", finalPrice
        ));
        recordActivity("CLOSED", "An auction has closed", auctionId);
    }

    public void publishNewItem(Long auctionId, String title) {
        recordActivity("NEW_ITEM", "New listing live: " + title, auctionId);
    }

    public void publishUserNotification(Long userId, NotificationResponse notification) {
        List<SseEmitter> list = userEmitters.snapshot(userId);
        if (list.isEmpty()) return;

        for (SseEmitter emitter : list) {
            sendEvent(emitter, SseEmitter.event().name("NOTIFICATION").data(notification));
        }
    }

    public synchronized List<ActivityEvent> getRecentActivityFeed() {
        return new ArrayList<>(recentActivityFeed);
    }

    public void hideAuctionActivity(Long auctionId) {
        synchronized (this) {
            recentActivityFeed.removeIf(activity -> auctionId.equals(activity.auctionId()));
        }
        for (SseEmitter emitter : activityEmitters) {
            sendEvent(emitter, SseEmitter.event().name("HIDE_AUCTION").data(Map.of("auctionId", auctionId)));
        }
    }

    private void broadcastCurrentViewerCount(Long auctionId) {
        if (shuttingDown.get()) {
            return;
        }
        if (!beginViewerDrain(auctionId)) {
            return;
        }
        try {
            while (!shuttingDown.get() && continueViewerDrain(auctionId)) {
                List<SseEmitter> snapshot = auctionEmitters.snapshot(auctionId);
                if (snapshot.isEmpty()) {
                    continue;
                }
                int currentCount = snapshot.size();
                SseEmitter.SseEventBuilder event = SseEmitter.event()
                        .name("VIEWERS")
                        .data(Map.of("auctionId", auctionId, "viewers", Math.max(0, currentCount)));
                for (SseEmitter target : snapshot) {
                    EmitterEntry entry = emitters.get(target);
                    if (entry != null && entry.isReadyForBroadcasts()) {
                        sendEvent(target, event);
                    }
                }
            }
        } finally {
            resetViewerDrainIfInterrupted(auctionId);
        }
    }

    private boolean beginViewerDrain(Long auctionId) {
        boolean[] shouldDrain = new boolean[1];
        viewerStates.compute(auctionId, (ignored, state) -> {
            ViewerBroadcastState target = state == null ? new ViewerBroadcastState() : state;
            target.dirty = true;
            if (!target.draining) {
                target.draining = true;
                shouldDrain[0] = true;
            }
            return target;
        });
        return shouldDrain[0];
    }

    private boolean continueViewerDrain(Long auctionId) {
        boolean[] shouldContinue = new boolean[1];
        viewerStates.computeIfPresent(auctionId, (ignored, state) -> {
            if (state.dirty) {
                state.dirty = false;
                shouldContinue[0] = true;
                return state;
            }
            state.draining = false;
            return auctionEmitters.count(auctionId) == 0 ? null : state;
        });
        return shouldContinue[0];
    }

    private void resetViewerDrainIfInterrupted(Long auctionId) {
        viewerStates.computeIfPresent(auctionId, (ignored, state) -> {
            if (shuttingDown.get() || !state.draining) {
                if (shuttingDown.get()) {
                    state.draining = false;
                    state.dirty = false;
                }
                return auctionEmitters.count(auctionId) == 0 ? null : state;
            }
            state.draining = false;
            return (!state.dirty && auctionEmitters.count(auctionId) == 0) ? null : state;
        });
    }

    private void recordActivity(String type, String message, Long auctionId) {
        ActivityEvent activity = new ActivityEvent(type, message, auctionId, Instant.now());
        synchronized (this) {
            recentActivityFeed.addFirst(activity);
            if (recentActivityFeed.size() > MAX_RECENT_EVENTS) recentActivityFeed.removeLast();
        }
        for (SseEmitter emitter : activityEmitters) {
            sendEvent(emitter, SseEmitter.event().name("ACTIVITY").data(activity));
        }
    }

    private String maskName(String name) {
        if (name == null || name.isBlank()) return "A bidder";
        String[] parts = name.trim().split("\\s+");
        return parts.length == 1 ? parts[0] : parts[0] + " " + parts[parts.length - 1].charAt(0) + ".";
    }

    private void sendToAuction(Long auctionId, String eventName, Object data) {
        List<SseEmitter> list = auctionEmitters.snapshot(auctionId);
        if (list.isEmpty()) return;

        for (SseEmitter emitter : list) {
            sendEvent(emitter, SseEmitter.event().name(eventName).data(data));
        }
    }

    private static final ScheduledFuture<?> SENTINEL_ALREADY_RETIRED = new ScheduledFuture<>() {
        @Override public long getDelay(TimeUnit unit) { return 0; }
        @Override public int compareTo(java.util.concurrent.Delayed o) { return 0; }
        @Override public boolean cancel(boolean mayInterruptIfRunning) { return false; }
        @Override public boolean isCancelled() { return false; }
        @Override public boolean isDone() { return true; }
        @Override public Object get() { return null; }
        @Override public Object get(long timeout, TimeUnit unit) { return null; }
    };

    private static final class ViewerBroadcastState {
        private boolean dirty;
        private boolean draining;
    }

    private static final class EmitterEntry {
        private final SseEmitter emitter;
        private final Runnable channelCleanup;
        private final AtomicBoolean heartbeatInFlight = new AtomicBoolean();
        private volatile boolean readyForBroadcasts;
        private volatile boolean retired;
        private ScheduledFuture<?> heartbeatTask;

        private EmitterEntry(SseEmitter emitter, Runnable channelCleanup) {
            this.emitter = emitter;
            this.channelCleanup = channelCleanup;
        }

        private boolean isActive() {
            return !retired;
        }

        private synchronized boolean markReadyIfActive() {
            if (retired) {
                return false;
            }
            readyForBroadcasts = true;
            return true;
        }

        private boolean isReadyForBroadcasts() {
            return readyForBroadcasts && !retired;
        }

        private synchronized boolean attachHeartbeat(ScheduledFuture<?> task) {
            if (retired) {
                return false;
            }
            this.heartbeatTask = task;
            return true;
        }

        private synchronized ScheduledFuture<?> markRetiredAndDetachTask() {
            if (retired) {
                return SENTINEL_ALREADY_RETIRED;
            }
            retired = true;
            readyForBroadcasts = false;
            ScheduledFuture<?> task = heartbeatTask;
            heartbeatTask = null;
            return task;
        }
    }
}
