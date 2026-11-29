package com.bidglass.dto;

import java.time.Instant;

public record ActivityEvent(String type, String message, Long auctionId, Instant createdAt) {}
