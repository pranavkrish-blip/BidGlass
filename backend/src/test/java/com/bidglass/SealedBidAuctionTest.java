package com.bidglass;

import com.bidglass.domain.Bid;
import com.bidglass.domain.SealedBidAuction;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.exception.InvalidBidException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SealedBidAuctionTest {

    private SealedBidAuction newSealedAuction() {
        SealedBidAuction a = new SealedBidAuction();
        a.setId(2L);
        a.setTitle("Rare Manuscript");
        a.setCategory("Books");
        a.setStartPrice(new BigDecimal("5000.00"));
        a.setCurrentPrice(new BigDecimal("5000.00"));
        a.setMinIncrement(new BigDecimal("500.00"));
        a.setStartTime(Instant.now().minus(10, ChronoUnit.MINUTES));
        a.setEndTime(Instant.now().plus(60, ChronoUnit.MINUTES));
        a.setStatus(AuctionStatus.LIVE);
        a.setCreatedById(1L);
        return a;
    }

    @Test
    void hidesBidsAndResolvesHighestBidder() {
        SealedBidAuction a = newSealedAuction();
        assertFalse(a.isBidVisible());

        // Below startPrice fails
        assertThrows(InvalidBidException.class, () -> a.validateBid(new BigDecimal("4999.00"), 10L));

        // User 10 bids 6000, User 11 bids 7500
        Bid b1 = new Bid(2L, 10L, new BigDecimal("6000.00"));
        Bid b2 = new Bid(2L, 11L, new BigDecimal("7500.00"));
        a.setExistingBids(List.of(b2, b1));

        // User 10 cannot submit <= their previous bid
        assertThrows(InvalidBidException.class, () -> a.validateBid(new BigDecimal("6000.00"), 10L));
        // User 10 can raise their bid
        assertDoesNotThrow(() -> a.validateBid(new BigDecimal("8000.00"), 10L));

        // Resolve winner picks highest
        assertEquals(11L, a.resolveWinner());
    }
}
