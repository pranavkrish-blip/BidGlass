package com.bidglass.service;

import com.bidglass.dto.ActivityEvent;
import com.bidglass.dto.AuctionDtos.NotificationResponse;
import com.bidglass.util.EmitterRegistry;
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
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Central Server-Sent Events (SSE) hub for live auction updates, viewer counts, and user notifications.
 * // CONCEPT [P5: LinkedList / Deque] — bounded Deque keeps the most recent platform activity feed
 */
@Service
public class EventPublisher {

    private static final long SSE_TIMEOUT_MS = 30 * 60 * 1000L; // 30 min
    private static final int MAX_RECENT_EVENTS = 50;

    private final EmitterRegistry<Long, SseEmitter> auctionEmitters = new EmitterRegistry<>();
    private final EmitterRegistry<Long, SseEmitter> userEmitters = new EmitterRegistry<>();
    private final CopyOnWriteArrayList<SseEmitter> activityEmitters = new CopyOnWriteArrayList<>();

    // CONCEPT [P5: LinkedList / Deque] — LinkedList used as a bounded double-ended queue (addFirst/removeLast)
    private final Deque<ActivityEvent> recentActivityFeed = new LinkedList<>();

    public SseEmitter subscribeAuction(Long auctionId) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        int count = auctionEmitters.add(auctionId, emitter);

        Runnable cleanup = () -> {
            int remaining = auctionEmitters.remove(auctionId, emitter);
            broadcastViewerCount(auctionId, remaining);
        };
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(e -> cleanup.run());

        try {
            emitter.send(SseEmitter.event().name("CONNECTED").data(Map.of("auctionId", auctionId, "viewers", count)));
            broadcastViewerCount(auctionId, count);
        } catch (IOException e) {
            cleanup.run();
        }
        return emitter;
    }

    public SseEmitter subscribeUser(Long userId) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        userEmitters.add(userId, emitter);
        emitter.onCompletion(() -> userEmitters.remove(userId, emitter));
        emitter.onTimeout(() -> userEmitters.remove(userId, emitter));
        emitter.onError(e -> userEmitters.remove(userId, emitter));

        try {
            emitter.send(SseEmitter.event().name("CONNECTED").data(Map.of("userId", userId)));
        } catch (IOException e) {
            userEmitters.remove(userId, emitter);
        }
        return emitter;
    }

    public SseEmitter subscribeActivity() {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        activityEmitters.add(emitter);
        emitter.onCompletion(() -> activityEmitters.remove(emitter));
        emitter.onTimeout(() -> activityEmitters.remove(emitter));
        emitter.onError(e -> activityEmitters.remove(emitter));
        try {
            emitter.send(SseEmitter.event().name("CONNECTED").data(Map.of("connected", true)));
        } catch (IOException e) {
            activityEmitters.remove(emitter);
        }
        return emitter;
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
            try {
                emitter.send(SseEmitter.event().name("NOTIFICATION").data(notification));
            } catch (IOException e) {
                userEmitters.remove(userId, emitter);
            }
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
            try {
                emitter.send(SseEmitter.event().name("HIDE_AUCTION").data(Map.of("auctionId", auctionId)));
            } catch (IOException e) {
                activityEmitters.remove(emitter);
            }
        }
    }

    private void broadcastViewerCount(Long auctionId, int count) {
        sendToAuction(auctionId, "VIEWERS", Map.of("auctionId", auctionId, "viewers", Math.max(0, count)));
    }

    private void recordActivity(String type, String message, Long auctionId) {
        ActivityEvent activity = new ActivityEvent(type, message, auctionId, Instant.now());
        synchronized (this) {
            recentActivityFeed.addFirst(activity);
            if (recentActivityFeed.size() > MAX_RECENT_EVENTS) recentActivityFeed.removeLast();
        }
        for (SseEmitter emitter : activityEmitters) {
            try {
                emitter.send(SseEmitter.event().name("ACTIVITY").data(activity));
            } catch (IOException e) {
                activityEmitters.remove(emitter);
            }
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
            try {
                emitter.send(SseEmitter.event().name(eventName).data(data));
            } catch (IOException e) {
                auctionEmitters.remove(auctionId, emitter);
            }
        }
    }
}
