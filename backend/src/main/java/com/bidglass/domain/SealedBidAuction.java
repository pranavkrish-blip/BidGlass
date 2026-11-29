package com.bidglass.domain;

import com.bidglass.exception.AuctionClosedException;
import com.bidglass.exception.InvalidBidException;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.Transient;
import java.math.BigDecimal;
import java.util.List;

/**
 * Sealed-bid auction: bids are hidden until close; one bid per user (may raise); highest wins.
 * // CONCEPT [P2: Inheritance + overriding] — extends Auction with sealed-bid-specific rules
 */
@Entity
@DiscriminatorValue("SEALED_BID")
public class SealedBidAuction extends Auction {

    /**
     * Temporarily holds existing bids for validation (injected by BidService before calling validateBid).
     * Not persisted.
     */
    @Transient
    private List<Bid> existingBids;

    public void setExistingBids(List<Bid> existingBids) {
        this.existingBids = existingBids;
    }

    @Override
    public void validateBid(BigDecimal amount, Long bidderId) {
        if (!isLive()) {
            throw new AuctionClosedException("This auction is no longer accepting bids.");
        }

        if (amount.compareTo(getStartPrice()) < 0) {
            throw new InvalidBidException(
                String.format("Bid must be at least ₹%s.", getStartPrice())
            );
        }

        // Sealed: user may raise their own bid, but the new amount must be higher
        if (existingBids != null) {
            for (Bid existing : existingBids) {
                if (existing.getBidderId().equals(bidderId)) {
                    if (amount.compareTo(existing.getAmount()) <= 0) {
                        throw new InvalidBidException(
                            String.format("Your new bid must exceed your previous bid of ₹%s.", existing.getAmount())
                        );
                    }
                }
            }
        }
    }

    @Override
    public void applyBid(Bid bid) {
        // Sealed: don't reveal currentPrice or highestBidderId until close
        // We track internally but never expose to other users
        // The actual highest is computed at close time
    }

    @Override
    // CONCEPT [P2: Dynamic Method Dispatch] — resolveWinner selects highest sealed bid at close time
    public Long resolveWinner() {
        // This will be called by ClosingService which passes all bids
        // The winner is determined by the highest bid amount
        if (existingBids == null || existingBids.isEmpty()) {
            return null;
        }

        Bid highest = null;
        for (Bid bid : existingBids) {
            if (highest == null || bid.getAmount().compareTo(highest.getAmount()) > 0) {
                highest = bid;
            }
        }
        return highest != null ? highest.getBidderId() : null;
    }

    @Override
    public boolean isBidVisible() {
        // CONCEPT [P2: Abstract class] — sealed bids are hidden from other users
        return false;
    }
}
