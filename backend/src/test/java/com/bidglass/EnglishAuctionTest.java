package com.bidglass;

import com.bidglass.domain.Bid;
import com.bidglass.domain.EnglishAuction;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.exception.AuctionClosedException;
import com.bidglass.exception.InvalidBidException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.*;

class EnglishAuctionTest {

    private EnglishAuction newLiveAuction() {
        EnglishAuction a = new EnglishAuction();
        a.setId(1L);
        a.setTitle("Vintage Watch");
        a.setCategory("Collectibles");
        a.setStartPrice(new BigDecimal("1000.00"));
        a.setCurrentPrice(new BigDecimal("1000.00"));
        a.setMinIncrement(new BigDecimal("100.00"));
        a.setStartTime(Instant.now().minus(10, ChronoUnit.MINUTES));
        a.setEndTime(Instant.now().plus(30, ChronoUnit.MINUTES));
        a.setStatus(AuctionStatus.LIVE);
        a.setCreatedById(1L);
        return a;
    }

    @Test
    void firstBidCanEqualStartPriceAndSubsequentMustMeetIncrement() {
        EnglishAuction a = newLiveAuction();

        // First bid at startPrice succeeds
        assertDoesNotThrow(() -> a.validateBid(new BigDecimal("1000.00"), 10L));
        Bid first = new Bid(1L, 10L, new BigDecimal("1000.00"));
        a.applyBid(first);
        assertEquals(new BigDecimal("1000.00"), a.getCurrentPrice());
        assertEquals(10L, a.resolveWinner());

        // Same user cannot outbid themselves
        assertThrows(InvalidBidException.class, () -> a.validateBid(new BigDecimal("1100.00"), 10L));

        // Another user below increment fails
        assertThrows(InvalidBidException.class, () -> a.validateBid(new BigDecimal("1050.00"), 11L));

        // Another user at current + minIncrement succeeds
        assertDoesNotThrow(() -> a.validateBid(new BigDecimal("1100.00"), 11L));
        a.applyBid(new Bid(1L, 11L, new BigDecimal("1100.00")));
        assertEquals(11L, a.resolveWinner());
    }

    @Test
    void closedAuctionRejectsBids() {
        EnglishAuction a = newLiveAuction();
        a.setStatus(AuctionStatus.ENDED);
        assertThrows(AuctionClosedException.class, () -> a.validateBid(new BigDecimal("1200.00"), 10L));
    }
}
