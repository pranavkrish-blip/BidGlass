package com.bidglass.service;

import com.bidglass.concurrency.KeyedLockRegistry;
import com.bidglass.domain.Auction;
import com.bidglass.domain.Bid;
import com.bidglass.domain.SealedBidAuction;
import com.bidglass.domain.Watch;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.NotificationType;
import com.bidglass.exception.AuctionClosedException;
import com.bidglass.exception.AuctionNotFoundException;
import com.bidglass.repository.AuctionRepository;
import com.bidglass.repository.BidRepository;
import com.bidglass.repository.WatchRepository;
import com.bidglass.util.CurrencyFormatter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Handles activating scheduled auctions, watcher alerts, and closing expired or manually-closed auctions.
 * // CONCEPT [P2: Dynamic Method Dispatch] — loops List<Auction> and calls auction.resolveWinner()
 */
@Service
public class ClosingService {

    private static final long ENDING_SOON_ALERT_SECONDS = 300L;

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final WatchRepository watchRepository;
    private final NotificationService notificationService;
    private final EventPublisher eventPublisher;
    private final AuctionService auctionService;
    private final KeyedLockRegistry<Long> lockRegistry;
    private final TransactionTemplate transactionTemplate;

    public ClosingService(AuctionRepository auctionRepository,
                          BidRepository bidRepository,
                          WatchRepository watchRepository,
                          NotificationService notificationService,
                          EventPublisher eventPublisher,
                          AuctionService auctionService,
                          KeyedLockRegistry<Long> lockRegistry,
                          TransactionTemplate transactionTemplate) {
        this.auctionRepository = auctionRepository;
        this.bidRepository = bidRepository;
        this.watchRepository = watchRepository;
        this.notificationService = notificationService;
        this.eventPublisher = eventPublisher;
        this.auctionService = auctionService;
        this.lockRegistry = lockRegistry;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * Activate scheduled auctions whose start time has arrived, notify watchers 5 min before close,
     * and close expired live auctions.
     */
    public int processDueAuctions() {
        Instant now = Instant.now();

        List<Auction> toStart = auctionRepository.findScheduledToStart(now);
        for (Auction scheduled : toStart) {
            if (!scheduled.getEndTime().isAfter(now)) {
                continue;
            }
            scheduled.setStatus(AuctionStatus.LIVE);
            auctionRepository.save(scheduled);
            eventPublisher.publishNewItem(scheduled.getId(), scheduled.getTitle());

            for (Watch w : watchRepository.findByAuctionId(scheduled.getId())) {
                if (w.isRemindOnStart()) {
                    notificationService.notifyCustom(
                            w.getUserId(),
                            NotificationType.NEW_ITEM,
                            scheduled.getId(),
                            "Reminder: " + scheduled.getTitle() + " is now live for bidding."
                    );
                    w.setRemindOnStart(false);
                    watchRepository.save(w);
                }
            }
        }

        List<Auction> endingSoon = auctionRepository.findEndingSoon(AuctionStatus.LIVE, now.plusSeconds(ENDING_SOON_ALERT_SECONDS));
        for (Auction auction : endingSoon) {
            if (!auction.getEndTime().isAfter(now)) {
                continue;
            }
            for (Watch w : watchRepository.findByAuctionId(auction.getId())) {
                if (!w.isEndingSoonNotified()) {
                    notificationService.notify(w.getUserId(), NotificationType.ENDING_SOON, auction.getId(), auction.getTitle());
                    w.setEndingSoonNotified(true);
                    watchRepository.save(w);
                }
            }
        }

        // CONCEPT [P2: Dynamic Method Dispatch] — iterate List<Auction> of mixed English/SealedBid subclasses
        List<Auction> expired = auctionRepository.findExpiredLiveAuctions(now);
        int closedCount = 0;
        for (Auction auction : expired) {
            if (closeAuctionInternal(auction.getId(), false)) {
                closedCount++;
            }
        }
        return closedCount;
    }

    public Auction closeManually(Long auctionId) {
        closeAuctionInternal(auctionId, true);
        return auctionRepository.findById(auctionId)
                .orElseThrow(() -> new AuctionNotFoundException("Auction not found."));
    }

    private boolean closeAuctionInternal(Long auctionId, boolean failIfNotLive) {
        Object lock = lockRegistry.lockFor(auctionId);
        CloseOutcome outcome;

        synchronized (lock) {
            outcome = transactionTemplate.execute(status -> {
                Auction auction = auctionRepository.findById(auctionId)
                        .orElseThrow(() -> new AuctionNotFoundException("Auction not found."));

                if (auction.hasEnded()) {
                    if (failIfNotLive) {
                        throw new AuctionClosedException("Auction is already closed.");
                    }
                    return null;
                }

                List<Bid> bids = bidRepository.findByAuctionIdOrderByAmountDesc(auctionId);
                if (auction instanceof SealedBidAuction sealed) {
                    sealed.setExistingBids(bids);
                }

                // CONCEPT [P2: Dynamic Method Dispatch] — resolves winner polymorphically via subclass override
                Long winnerId = auction.resolveWinner();
                BigDecimal finalPrice = auction.getCurrentPrice();

                if (auction instanceof SealedBidAuction && !bids.isEmpty()) {
                    finalPrice = bids.get(0).getAmount();
                    auction.setCurrentPrice(finalPrice);
                    auction.setHighestBidderId(winnerId);
                }

                auction.setWinnerId(winnerId);
                auction.setStatus(AuctionStatus.ENDED);
                auctionRepository.save(auction);

                // CONCEPT [P5: HashSet] — collect unique losing bidder IDs without duplicates
                Set<Long> losingBidders = new HashSet<>();
                for (Bid b : bids) {
                    if (winnerId == null || !b.getBidderId().equals(winnerId)) {
                        losingBidders.add(b.getBidderId());
                    }
                }

                return new CloseOutcome(auction.getId(), auction.getTitle(), auction.getCreatedById(), winnerId, finalPrice, losingBidders);
            });
        }

        if (outcome == null) {
            return false;
        }

        auctionService.evictCache(auctionId);
        eventPublisher.publishClosed(outcome.auctionId(), outcome.winnerId(), outcome.finalPrice());

        String priceStr = CurrencyFormatter.formatIndianNumber(outcome.finalPrice());
        if (outcome.winnerId() != null) {
            notificationService.notify(outcome.winnerId(), NotificationType.WON, outcome.auctionId(), outcome.title(), priceStr);
        }
        for (Long loserId : outcome.losingBidders()) {
            notificationService.notify(loserId, NotificationType.LOST, outcome.auctionId(), outcome.title(), priceStr);
        }
        notificationService.notify(outcome.createdById(), NotificationType.AUCTION_CLOSED, outcome.auctionId(), outcome.title());

        return true;
    }

    private record CloseOutcome(
            Long auctionId,
            String title,
            Long createdById,
            Long winnerId,
            BigDecimal finalPrice,
            Set<Long> losingBidders
    ) {}
}
