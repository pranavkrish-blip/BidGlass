package com.bidglass.web;

import com.bidglass.domain.User;
import com.bidglass.service.EventPublisher;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
public class StreamController {

    private final EventPublisher eventPublisher;

    public StreamController(EventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    @GetMapping(value = "/api/auctions/{id}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamAuction(@PathVariable Long id) {
        return eventPublisher.subscribeAuction(id);
    }

    @GetMapping(value = "/api/me/notifications/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasRole('USER')")
    public SseEmitter streamNotifications(@AuthenticationPrincipal User user) {
        return eventPublisher.subscribeUser(user.getId());
    }
}
