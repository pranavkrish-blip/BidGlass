package com.bidglass.domain;

import com.bidglass.contract.Biddable;
import com.bidglass.contract.Closable;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.AuctionType;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Abstract base class for all auction types.
 * // CONCEPT [P2: Abstract class] — defines the contract for auction behaviour;
 *    subclasses implement validateBid, applyBid, resolveWinner, isBidVisible
 */
@Entity
@Table(name = "auctions")
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn(name = "type", discriminatorType = DiscriminatorType.STRING)
public abstract class Auction implements Biddable, Closable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(length = 2000)
    private String description;

    @Column(nullable = false)
    private String category;

    private String imageUrl;

    // CONCEPT [P1: static & final] — final not used on entity fields (JPA needs setters),
    //   but money uses BigDecimal to avoid floating-point errors
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal startPrice;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal minIncrement;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal currentPrice;

    @Column(nullable = false)
    private Instant startTime;

    @Column(nullable = false)
    private Instant endTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AuctionStatus status = AuctionStatus.SCHEDULED;

    @Column(name = "hidden_from_public", nullable = false)
    private boolean hiddenFromPublic = false;

    private Long highestBidderId;
    private Long winnerId;

    @Column(nullable = false)
    private Long createdById;

    // CONCEPT [P4: Thread synchronization] — @Version enables optimistic locking as a
    //   second safety net alongside the per-auction synchronized block in BidService
    @Version
    private Long version;

    // --- Abstract methods (subclasses must implement) ---

    /**
     * Validate whether the given bid is acceptable for this auction type.
     * // CONCEPT [P2: Abstract class] — abstract method forces each auction type to define its own bid rules
     */
    public abstract void validateBid(BigDecimal amount, Long bidderId);

    /**
     * Apply an accepted bid (update currentPrice, highestBidderId, etc.).
     * // CONCEPT [P2: Abstract class] — abstract method for type-specific bid application
     */
    public abstract void applyBid(Bid bid);

    /**
     * Determine the winner when the auction closes.
     * // CONCEPT [P2: Dynamic Method Dispatch] — called polymorphically on Auction references
     */
    public abstract Long resolveWinner();

    /**
     * Whether individual bid amounts are visible to other users.
     * // CONCEPT [P2: Abstract class] — sealed bids hide amounts, English bids show them
     */
    public abstract boolean isBidVisible();

    // --- Concrete shared methods ---

    @Enumerated(EnumType.STRING)
    @Column(name = "type", insertable = false, updatable = false)
    private AuctionType type;

    @Override
    public boolean isLive() {
        return status == AuctionStatus.LIVE;
    }

    @Override
    public boolean hasEnded() {
        return status == AuctionStatus.ENDED || status == AuctionStatus.CANCELLED;
    }

    @Override
    public void performClose() {
        this.winnerId = resolveWinner();
        this.status = AuctionStatus.ENDED;
    }

    // --- Getters and Setters ---

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }

    public BigDecimal getStartPrice() { return startPrice; }
    public void setStartPrice(BigDecimal startPrice) { this.startPrice = startPrice; }

    public BigDecimal getMinIncrement() { return minIncrement; }
    public void setMinIncrement(BigDecimal minIncrement) { this.minIncrement = minIncrement; }

    public BigDecimal getCurrentPrice() { return currentPrice; }
    public void setCurrentPrice(BigDecimal currentPrice) { this.currentPrice = currentPrice; }

    public Instant getStartTime() { return startTime; }
    public void setStartTime(Instant startTime) { this.startTime = startTime; }

    public Instant getEndTime() { return endTime; }
    public void setEndTime(Instant endTime) { this.endTime = endTime; }

    public AuctionStatus getStatus() { return status; }
    public void setStatus(AuctionStatus status) { this.status = status; }

    public boolean isHiddenFromPublic() { return hiddenFromPublic; }
    public void setHiddenFromPublic(boolean hiddenFromPublic) { this.hiddenFromPublic = hiddenFromPublic; }

    public AuctionType getType() { return type; }
    public void setType(AuctionType type) { this.type = type; }

    public Long getHighestBidderId() { return highestBidderId; }
    public void setHighestBidderId(Long highestBidderId) { this.highestBidderId = highestBidderId; }

    public Long getWinnerId() { return winnerId; }
    public void setWinnerId(Long winnerId) { this.winnerId = winnerId; }

    public Long getCreatedById() { return createdById; }
    public void setCreatedById(Long createdById) { this.createdById = createdById; }

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
}
