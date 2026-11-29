package com.bidglass.service;

import com.bidglass.domain.Notification;
import com.bidglass.domain.enums.NotificationType;
import com.bidglass.dto.AuctionDtos.NotificationResponse;
import com.bidglass.exception.AuctionNotFoundException;
import com.bidglass.exception.UnauthorizedActionException;
import com.bidglass.repository.NotificationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Iterator;
import java.util.List;

/**
 * Persists user notifications and pushes them live via SSE.
 */
@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final EventPublisher eventPublisher;

    public NotificationService(NotificationRepository notificationRepository, EventPublisher eventPublisher) {
        this.notificationRepository = notificationRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public Notification notify(Long userId, NotificationType type, Long auctionId, Object... templateArgs) {
        // CONCEPT [P4: Enums] — calls enum's format() method backed by its template field
        String message = type.format(templateArgs);
        Notification saved = notificationRepository.save(new Notification(userId, type, message, auctionId));
        eventPublisher.publishUserNotification(userId, NotificationResponse.from(saved));
        return saved;
    }

    @Transactional
    public Notification notifyCustom(Long userId, NotificationType type, Long auctionId, String message) {
        Notification saved = notificationRepository.save(new Notification(userId, type, message, auctionId));
        eventPublisher.publishUserNotification(userId, NotificationResponse.from(saved));
        return saved;
    }

    public Page<NotificationResponse> getForUser(Long userId, Pageable pageable) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(NotificationResponse::from);
    }

    public long unreadCount(Long userId) {
        return notificationRepository.countByUserIdAndReadFalse(userId);
    }

    @Transactional
    public NotificationResponse markRead(Long userId, Long notificationId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new AuctionNotFoundException("Notification not found."));
        if (!notification.getUserId().equals(userId)) {
            throw new UnauthorizedActionException("You cannot modify another user's notification.");
        }
        notification.setRead(true);
        return NotificationResponse.from(notificationRepository.save(notification));
    }

    @Transactional
    public int markAllRead(Long userId) {
        return notificationRepository.markAllRead(userId);
    }

    /**
     * Cleanup helper removing expired read notifications from an in-memory batch.
     * // CONCEPT [P5: Iterator] — explicit Iterator with remove() avoids ConcurrentModificationException
     */
    @Transactional
    public int cleanupOldRead(List<Notification> batch, Instant cutoff) {
        int removed = 0;
        Iterator<Notification> it = batch.iterator();
        while (it.hasNext()) {
            Notification n = it.next();
            if (n.isRead() && n.getCreatedAt().isBefore(cutoff)) {
                notificationRepository.delete(n);
                it.remove();
                removed++;
            }
        }
        return removed;
    }
}
