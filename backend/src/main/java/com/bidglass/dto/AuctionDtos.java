package com.bidglass.dto;

import com.bidglass.domain.Auction;
import com.bidglass.domain.Bid;
import com.bidglass.domain.EnglishAuction;
import com.bidglass.domain.Notification;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.AuctionType;
import com.bidglass.domain.enums.NotificationType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Auction, Bid, and Notification DTO records.
 */
public final class AuctionDtos {

    private AuctionDtos() {}

    public record CreateAuctionRequest(
            @NotBlank(message = "Title is required") String title,
            @NotBlank(message = "Description is required") String description,
            @NotBlank(message = "Category is required") String category,
            @NotNull(message = "Auction type is required") AuctionType type,
            @NotNull(message = "Start price is required") @DecimalMin(value = "1.00", message = "Start price must be at least 1.00") BigDecimal startPrice,
            @NotNull(message = "Minimum increment is required") @DecimalMin(value = "1.00", message = "Minimum increment must be at least 1.00") BigDecimal minIncrement,
            @NotNull(message = "Start time is required") Instant startTime,
            @NotNull(message = "End time is required") Instant endTime,
            String imageUrl
    ) {}

    public record UpdateAuctionRequest(
            @NotBlank(message = "Title is required") String title,
            @NotBlank(message = "Description is required") String description,
            @NotBlank(message = "Category is required") String category,
            @DecimalMin(value = "1.00", message = "Start price must be at least 1.00") BigDecimal startPrice,
            @DecimalMin(value = "1.00", message = "Minimum increment must be at least 1.00") BigDecimal minIncrement,
            Instant startTime,
            Instant endTime,
            String imageUrl
    ) {}

    public record PlaceBidRequest(
            @NotNull(message = "Bid amount is required")
            @DecimalMin(value = "0.01", message = "Bid amount must be positive")
            BigDecimal amount
    ) {}

    public record AutoBidRequest(
            @NotNull(message = "Maximum auto-bid amount is required")
            @DecimalMin(value = "0.01", message = "Maximum auto-bid must be positive")
            BigDecimal maxAmount
    ) {}

    public record AutoBidResponse(
            Long auctionId,
            BigDecimal maxAmount,
            boolean active,
            Instant updatedAt
    ) {}

    public record WatchStatusResponse(
            Long auctionId,
            boolean watching,
            boolean remindOnStart
    ) {}

    public record WatchItemResponse(
            AuctionSummaryResponse auction,
            boolean remindOnStart,
            Instant createdAt
    ) {}

    public record PricePoint(
            BigDecimal amount,
            Instant placedAt
    ) {}

    public record PlatformLeaderboardEntry(
            Long userId,
            String name,
            long auctionsWon,
            BigDecimal totalSpent,
            long totalBids
    ) {}

    public record AuctionSummaryResponse(
            Long id,
            String title,
            String category,
            AuctionType type,
            AuctionStatus status,
            String imageUrl,
            BigDecimal startPrice,
            BigDecimal minIncrement,
            BigDecimal currentPrice,
            Instant startTime,
            Instant endTime,
            long bidCount,
            Long highestBidderId,
            Long winnerId,
            String winnerName,
            boolean hiddenFromPublic,
            boolean endingSoon
    ) {
        public static AuctionSummaryResponse from(Auction a, long bidCount) {
            return from(a, bidCount, null);
        }

        public static AuctionSummaryResponse from(Auction a, long bidCount, String winnerName) {
            AuctionType resolvedType = (a instanceof EnglishAuction) ? AuctionType.ENGLISH : AuctionType.SEALED_BID;
            boolean endingSoon = a.isLive() && a.getEndTime().isBefore(Instant.now().plusSeconds(1800));
            BigDecimal visiblePrice = (a.isBidVisible() || a.hasEnded()) ? a.getCurrentPrice() : a.getStartPrice();
            Long visibleLeader = (a.isBidVisible() || a.hasEnded()) ? a.getHighestBidderId() : null;
            return new AuctionSummaryResponse(
                    a.getId(), a.getTitle(), a.getCategory(), resolvedType, a.getStatus(),
                    a.getImageUrl(), a.getStartPrice(), a.getMinIncrement(), visiblePrice,
                    a.getStartTime(), a.getEndTime(), bidCount, visibleLeader, a.getWinnerId(), winnerName,
                    a.isHiddenFromPublic(), endingSoon
            );
        }
    }

    public record AuctionDetailResponse(
            Long id,
            String title,
            String description,
            String category,
            AuctionType type,
            AuctionStatus status,
            String imageUrl,
            BigDecimal startPrice,
            BigDecimal minIncrement,
            BigDecimal currentPrice,
            BigDecimal minimumNextBid,
            Instant startTime,
            Instant endTime,
            long bidCount,
            int uniqueBidders,
            Long highestBidderId,
            Long winnerId,
            String winnerName,
            BigDecimal mySealedBid,
            BigDecimal myAutoBid,
            boolean watching,
            boolean remindOnStart,
            List<LeaderboardEntry> leaderboard
    ) {}

    public record LeaderboardEntry(
            Long bidderId,
            String bidderName,
            BigDecimal highestBid,
            int bidCount
    ) {}

    public record BidResponse(
            Long id,
            Long auctionId,
            Long bidderId,
            String bidderName,
            BigDecimal amount,
            Instant placedAt
    ) {
        public static BidResponse from(Bid bid, String bidderName) {
            return new BidResponse(bid.getId(), bid.getAuctionId(), bid.getBidderId(), bidderName, bid.getAmount(), bid.getPlacedAt());
        }
    }

    public record BidListResponse(
            boolean bidsVisible,
            long count,
            List<BidResponse> bids,
            List<PricePoint> priceSeries,
            BigDecimal lowestAmount,
            BigDecimal highestAmount
    ) {}

    public record MyBidSummaryResponse(
            Long auctionId,
            String title,
            String category,
            String imageUrl,
            AuctionType type,
            AuctionStatus status,
            Instant endTime,
            BigDecimal myHighestBid,
            BigDecimal currentPrice,
            String bidState
    ) {}

    public record NotificationResponse(
            Long id,
            NotificationType type,
            String message,
            Long auctionId,
            boolean read,
            Instant createdAt
    ) {
        public static NotificationResponse from(Notification n) {
            return new NotificationResponse(n.getId(), n.getType(), n.getMessage(), n.getAuctionId(), n.isRead(), n.getCreatedAt());
        }
    }
}
