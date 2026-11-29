package com.bidglass.contract;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Contract for objects that can accept bids.
 * // CONCEPT [P2: Interface default method] — canAcceptBids provides reusable time-window logic
 * // CONCEPT [P2: Interface static method] — minimumNext is a pure utility that doesn't need an instance
 * // CONCEPT [P2: Interface private method] — isWithinTimeWindow is a private helper used by default method
 */
public interface Biddable {

    BigDecimal getStartPrice();
    BigDecimal getMinIncrement();
    BigDecimal getCurrentPrice();
    Instant getStartTime();
    Instant getEndTime();
    boolean isLive();

    /**
     * Check whether this item can accept bids right now.
     * // CONCEPT [P2: Interface default method] — provides shared logic across auction types
     */
    default boolean canAcceptBids(Instant now) {
        return isLive() && isWithinTimeWindow(now);
    }

    /**
     * Calculate the minimum next bid amount.
     * // CONCEPT [P2: Interface static method] — pure utility, no instance needed
     */
    static BigDecimal minimumNext(BigDecimal currentPrice, BigDecimal minIncrement) {
        return currentPrice.add(minIncrement);
    }

    /**
     * Check if the current time falls within the auction's time window.
     * // CONCEPT [P2: Interface private method] — private helper reused by default method
     */
    private boolean isWithinTimeWindow(Instant now) {
        return !now.isBefore(getStartTime()) && now.isBefore(getEndTime());
    }
}
