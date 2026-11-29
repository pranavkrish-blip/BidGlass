package com.bidglass.domain.enums;

/**
 * Lifecycle status of an auction.
 * // CONCEPT [P4: Enums] — enum representing auction lifecycle states, used in switch statements
 */
public enum AuctionStatus {
    SCHEDULED,
    LIVE,
    ENDED,
    CANCELLED
}
