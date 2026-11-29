package com.bidglass.domain;

import com.bidglass.domain.enums.PaymentStatus;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Persistent payment session for a closed auction won by a bidder.
 */
@Entity
@Table(name = "payment_sessions")
public class PaymentSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long auctionId;

    @Column(nullable = false)
    private Long winnerUserId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private PaymentStatus status = PaymentStatus.PENDING;

    @Column(nullable = false)
    private Instant deadline;

    @Column(nullable = false, length = 64)
    private String reference;

    @Column
    private Instant paidAt;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public PaymentSession() {}

    public PaymentSession(Long auctionId, Long winnerUserId, BigDecimal amount, Instant deadline, String reference, Instant createdAt) {
        this.auctionId = auctionId;
        this.winnerUserId = winnerUserId;
        this.amount = amount;
        this.status = PaymentStatus.PENDING;
        this.deadline = deadline;
        this.reference = reference;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getAuctionId() { return auctionId; }
    public void setAuctionId(Long auctionId) { this.auctionId = auctionId; }

    public Long getWinnerUserId() { return winnerUserId; }
    public void setWinnerUserId(Long winnerUserId) { this.winnerUserId = winnerUserId; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public PaymentStatus getStatus() { return status; }
    public void setStatus(PaymentStatus status) { this.status = status; }

    public Instant getDeadline() { return deadline; }
    public void setDeadline(Instant deadline) { this.deadline = deadline; }

    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }

    public Instant getPaidAt() { return paidAt; }
    public void setPaidAt(Instant paidAt) { this.paidAt = paidAt; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
