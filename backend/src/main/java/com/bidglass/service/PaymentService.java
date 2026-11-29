package com.bidglass.service;

import com.bidglass.concurrency.KeyedLockRegistry;
import com.bidglass.domain.Auction;
import com.bidglass.domain.PaymentSession;
import com.bidglass.domain.User;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.NotificationType;
import com.bidglass.domain.enums.PaymentStatus;
import com.bidglass.domain.enums.Role;
import com.bidglass.dto.PaymentDtos.PaymentSessionResponse;
import com.bidglass.exception.AuctionException;
import com.bidglass.exception.AuctionNotFoundException;
import com.bidglass.exception.UnauthorizedActionException;
import com.bidglass.repository.AuctionRepository;
import com.bidglass.repository.PaymentSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;

/**
 * Manages post-auction demo payment sessions with a server-enforced 4-minute countdown.
 */
@Service
public class PaymentService {

    public static final long PAYMENT_WINDOW_SECONDS = 240L;

    private final KeyedLockRegistry<Long> lockRegistry;
    private final TransactionTemplate transactionTemplate;
    private final AuctionRepository auctionRepository;
    private final PaymentSessionRepository paymentSessionRepository;
    private final NotificationService notificationService;

    public PaymentService(KeyedLockRegistry<Long> lockRegistry,
                          TransactionTemplate transactionTemplate,
                          AuctionRepository auctionRepository,
                          PaymentSessionRepository paymentSessionRepository,
                          NotificationService notificationService) {
        this.lockRegistry = lockRegistry;
        this.transactionTemplate = transactionTemplate;
        this.auctionRepository = auctionRepository;
        this.paymentSessionRepository = paymentSessionRepository;
        this.notificationService = notificationService;
    }

    public PaymentSessionResponse startOrGetPayment(Long auctionId, User user) {
        requireBidder(user);
        Object lock = lockRegistry.lockFor(auctionId);
        synchronized (lock) {
            return transactionTemplate.execute(status -> {
                Auction auction = loadPayableAuction(auctionId, user);
                Instant now = Instant.now();

                PaymentSession session = paymentSessionRepository.findByAuctionId(auctionId)
                        .orElseGet(() -> paymentSessionRepository.save(new PaymentSession(
                                auctionId,
                                user.getId(),
                                auction.getCurrentPrice(),
                                now.plusSeconds(PAYMENT_WINDOW_SECONDS),
                                generateReference(auctionId),
                                now
                        )));

                expireIfPastDeadline(session, now);
                return PaymentSessionResponse.from(session, auction.getTitle(), user.getName(), now);
            });
        }
    }

    public PaymentSessionResponse getPayment(Long auctionId, User user) {
        requireBidder(user);
        Object lock = lockRegistry.lockFor(auctionId);
        synchronized (lock) {
            return transactionTemplate.execute(status -> {
                Auction auction = loadPayableAuction(auctionId, user);
                Instant now = Instant.now();

                PaymentSession session = paymentSessionRepository.findByAuctionId(auctionId)
                        .orElseThrow(() -> new AuctionException("NOT_FOUND", "Payment session has not been started yet."));

                expireIfPastDeadline(session, now);
                return PaymentSessionResponse.from(session, auction.getTitle(), user.getName(), now);
            });
        }
    }

    public PaymentSessionResponse confirmPayment(Long auctionId, User user) {
        requireBidder(user);
        Object lock = lockRegistry.lockFor(auctionId);

        ConfirmOutcome outcome;
        synchronized (lock) {
            outcome = transactionTemplate.execute(status -> {
                Auction auction = loadPayableAuction(auctionId, user);
                Instant now = Instant.now();

                PaymentSession session = paymentSessionRepository.findByAuctionId(auctionId)
                        .orElseThrow(() -> new AuctionException("NOT_FOUND", "Payment session has not been started yet."));

                if (session.getStatus() == PaymentStatus.PAID) {
                    return new ConfirmOutcome(null, "ALREADY_PAID");
                }

                expireIfPastDeadline(session, now);
                if (session.getStatus() == PaymentStatus.EXPIRED) {
                    // Return outcome so EXPIRED state commits instead of rolling back on exception.
                    return new ConfirmOutcome(null, "EXPIRED");
                }

                session.setStatus(PaymentStatus.PAID);
                session.setPaidAt(now);
                PaymentSession saved = paymentSessionRepository.save(session);
                return new ConfirmOutcome(
                        PaymentSessionResponse.from(saved, auction.getTitle(), user.getName(), now),
                        "CONFIRMED"
                );
            });
        }

        if (outcome == null) {
            throw new IllegalStateException("Payment confirmation did not complete.");
        }
        if ("ALREADY_PAID".equals(outcome.code())) {
            throw new AuctionException("CONFLICT", "Payment has already been confirmed for this auction.");
        }
        if ("EXPIRED".equals(outcome.code())) {
            throw new AuctionException("CONFLICT", "Payment window has expired. Confirmation is no longer allowed.");
        }

        PaymentSessionResponse response = outcome.response();
        notificationService.notifyCustom(
                user.getId(),
                NotificationType.WON,
                auctionId,
                "Buyer reported a UPI payment for " + response.auctionTitle() + " (Ref: " + response.reference() + "). Settlement is not verified by BidGlass."
        );
        return response;
    }

    private void requireBidder(User user) {
        if (user == null) {
            throw new AuctionException("UNAUTHENTICATED", "Please log in to continue.");
        }
        if (user.getRole() != Role.USER) {
            throw new UnauthorizedActionException("Only bidder accounts can access auction payments.");
        }
    }

    private Auction loadPayableAuction(Long auctionId, User user) {
        Auction auction = auctionRepository.findById(auctionId)
                .orElseThrow(() -> new AuctionNotFoundException("Auction not found."));

        if (auction.getStatus() != AuctionStatus.ENDED || auction.getWinnerId() == null) {
            throw new AuctionException("CONFLICT", "Payment is only available after an auction closes with a winning bid.");
        }

        if (!auction.getWinnerId().equals(user.getId())) {
            throw new UnauthorizedActionException("Only the winning bidder can access payment for this auction.");
        }

        return auction;
    }

    private void expireIfPastDeadline(PaymentSession session, Instant now) {
        if (session.getStatus() == PaymentStatus.PENDING && !now.isBefore(session.getDeadline())) {
            session.setStatus(PaymentStatus.EXPIRED);
            paymentSessionRepository.save(session);
        }
    }

    private String generateReference(Long auctionId) {
        String token = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return "BG-PAY-" + auctionId + "-" + token;
    }

    private record ConfirmOutcome(PaymentSessionResponse response, String code) {}
}
