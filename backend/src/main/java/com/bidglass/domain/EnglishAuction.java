package com.bidglass.domain;

import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.exception.AuctionClosedException;
import com.bidglass.exception.InvalidBidException;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import java.math.BigDecimal;

/**
 * English (open ascending) auction: bids are public, highest wins.
 * // CONCEPT [P2: Inheritance + overriding] — extends Auction and overrides all abstract methods
 */
@Entity
@DiscriminatorValue("ENGLISH")
public class EnglishAuction extends Auction {

    @Override
    // CONCEPT [P2: Dynamic Method Dispatch] — this version runs when validateBid() is called on an Auction reference that is actually an EnglishAuction
    public void validateBid(BigDecimal amount, Long bidderId) {
        if (!isLive()) {
            // CONCEPT [P3: User-defined exceptions] — throw domain exception for closed auction
            throw new AuctionClosedException("This auction is no longer accepting bids.");
        }

        BigDecimal minimumBid;
        if (getCurrentPrice().compareTo(getStartPrice()) == 0 && getHighestBidderId() == null) {
            // First bid: must be >= startPrice
            minimumBid = getStartPrice();
        } else {
            // Later bids: must be >= currentPrice + minIncrement
            minimumBid = getCurrentPrice().add(getMinIncrement());
        }

        if (amount.compareTo(minimumBid) < 0) {
            // CONCEPT [P3: throw vs throws] — throwing a checked-style exception from validation
            throw new InvalidBidException(
                String.format("Bid must be at least ₹%s. You offered ₹%s.", minimumBid, amount)
            );
        }

        if (bidderId.equals(getHighestBidderId())) {
            throw new InvalidBidException("You are already the highest bidder.");
        }
    }

    @Override
    public void applyBid(Bid bid) {
        setCurrentPrice(bid.getAmount());
        setHighestBidderId(bid.getBidderId());
    }

    @Override
    public Long resolveWinner() {
        return getHighestBidderId();
    }

    @Override
    public boolean isBidVisible() {
        return true;
    }
}
