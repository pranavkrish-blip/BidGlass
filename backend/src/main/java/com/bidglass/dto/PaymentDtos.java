package com.bidglass.dto;

import com.bidglass.domain.PaymentSession;
import com.bidglass.domain.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

/**
 * Payment session response DTO.
 */
public final class PaymentDtos {

    private PaymentDtos() {}

    public record PaymentSessionResponse(
            Long id,
            Long auctionId,
            String auctionTitle,
            Long winnerUserId,
            String winnerName,
            BigDecimal amount,
            PaymentStatus status,
            Instant deadline,
            long remainingSeconds,
            String reference,
            Instant paidAt,
            Instant createdAt,
            Instant serverTime
    ) {
        public static PaymentSessionResponse from(PaymentSession session, String auctionTitle, String winnerName, Instant now) {
            long remaining = Math.max(0L, Duration.between(now, session.getDeadline()).getSeconds());
            if (session.getStatus() != PaymentStatus.PENDING) {
                remaining = 0L;
            }
            return new PaymentSessionResponse(
                    session.getId(),
                    session.getAuctionId(),
                    auctionTitle,
                    session.getWinnerUserId(),
                    winnerName,
                    session.getAmount(),
                    session.getStatus(),
                    session.getDeadline(),
                    remaining,
                    session.getReference(),
                    session.getPaidAt(),
                    session.getCreatedAt(),
                    now
            );
        }
    }
}
