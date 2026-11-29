package com.bidglass.web;

import com.bidglass.dto.ActivityEvent;
import com.bidglass.service.EventPublisher;
import com.bidglass.util.ApiResponse;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@RestController
public class ActivityController {

    private final EventPublisher eventPublisher;

    public ActivityController(EventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    @GetMapping("/api/activity/recent")
    public ApiResponse<List<ActivityEvent>> recent() {
        return ApiResponse.ok(eventPublisher.getRecentActivityFeed());
    }

    @GetMapping(value = "/api/activity/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream() {
        return eventPublisher.subscribeActivity();
    }
}
