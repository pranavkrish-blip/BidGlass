package com.bidglass.service;

import com.bidglass.concurrency.KeyedLockRegistry;
import com.bidglass.constants.AuctionConstants;
import com.bidglass.domain.Auction;
import com.bidglass.domain.AutoBid;
import com.bidglass.domain.Bid;
import com.bidglass.domain.EnglishAuction;
import com.bidglass.domain.SealedBidAuction;
import com.bidglass.domain.User;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.NotificationType;
import com.bidglass.domain.enums.Role;
import com.bidglass.dto.AuctionDtos.AutoBidResponse;
import com.bidglass.dto.AuctionDtos.BidResponse;
import com.bidglass.exception.AuctionClosedException;
import com.bidglass.exception.AuctionNotFoundException;
import com.bidglass.exception.InvalidBidException;
import com.bidglass.exception.UnauthorizedActionException;
import com.bidglass.repository.AuctionRepository;
import com.bidglass.repository.AutoBidRepository;
import com.bidglass.repository.BidRepository;
import com.bidglass.repository.UserRepository;
import com.bidglass.util.AuditLogFormatter;
import com.bidglass.util.CurrencyFormatter;
import com.bidglass.util.Metrics;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Core bidding engine: per-auction lock -> TransactionTemplate -> polymorphic validation & application -> proxy auto-bid -> SSE + notifications.
 * // CONCEPT [P4: Thread synchronization] — per-auction synchronized(lock) wraps TransactionTemplate so DB commit completes before lock release
 */
@Service
public class BidService {

    private static final Logger log = LoggerFactory.getLogger(BidService.class);
    private static final BigDecimal DATABASE_MAX_BID_AMOUNT = new BigDecimal("9999999999.99");

    @Value("${BIDGLASS_MAX_BID_AMOUNT:10000000.00}")
    private BigDecimal maximumBidAmount = new BigDecimal("10000000.00");

    private final KeyedLockRegistry<Long> lockRegistry;
    private final TransactionTemplate transactionTemplate;
    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final AutoBidRepository autoBidRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final EventPublisher eventPublisher;
    private final AuctionService auctionService;

    public BidService(KeyedLockRegistry<Long> lockRegistry,
                      TransactionTemplate transactionTemplate,
                      AuctionRepository auctionRepository,
                      BidRepository bidRepository,
                      AutoBidRepository autoBidRepository,
                      UserRepository userRepository,
                      NotificationService notificationService,
                      EventPublisher eventPublisher,
                      AuctionService auctionService) {
        this.lockRegistry = lockRegistry;
        this.transactionTemplate = transactionTemplate;
        this.auctionRepository = auctionRepository;
        this.bidRepository = bidRepository;
        this.autoBidRepository = autoBidRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.eventPublisher = eventPublisher;
        this.auctionService = auctionService;
    }

    @PostConstruct
    void validateMaximumBidConfiguration() {
        if (maximumBidAmount == null || maximumBidAmount.signum() <= 0
                || maximumBidAmount.compareTo(DATABASE_MAX_BID_AMOUNT) > 0) {
            throw new IllegalStateException("BIDGLASS_MAX_BID_AMOUNT must be positive and fit the bid database column.");
        }
    }

    public BidResponse placeBid(Long auctionId, User bidder, BigDecimal rawAmount) {
        if (bidder.getRole() == Role.ADMIN) {
            throw new UnauthorizedActionException("Admins cannot place bids.");
        }

        BigDecimal amount = rawAmount.setScale(AuctionConstants.MONEY_SCALE, RoundingMode.HALF_UP);
        enforceMaximumBid(amount);
        Object lock = lockRegistry.lockFor(auctionId);

        BidOutcome outcome;
        // CONCEPT [P4: Thread synchronization] — per-auction lock ensures sequential bid evaluation & commit per item
        synchronized (lock) {
            outcome = transactionTemplate.execute(status -> {
                Auction auction = auctionRepository.findById(auctionId)
                        .orElseThrow(() -> new AuctionNotFoundException("Auction not found."));

                Instant now = Instant.now();
                activateIfDue(auction, now);

                // CONCEPT [P2: Interface default method] — uses Biddable.canAcceptBids(now)
                if (!auction.canAcceptBids(now)) {
                    throw new AuctionClosedException("This auction is not currently open for bidding.");
                }

                Long previousLeaderId = auction.getHighestBidderId();
                BigDecimal previousPrice = auction.getCurrentPrice();

                if (auction instanceof SealedBidAuction sealed) {
                    List<Bid> existing = bidRepository.findByAuctionIdOrderByAmountDesc(auctionId);
                    sealed.setExistingBids(existing);
                }

                // CONCEPT [P2: Dynamic Method Dispatch] — runs EnglishAuction or SealedBidAuction validateBid() at runtime
                auction.validateBid(amount, bidder.getId());

                Bid bid = new Bid(auctionId, bidder.getId(), amount);
                Bid savedBid = bidRepository.save(bid);

                // CONCEPT [P2: Dynamic Method Dispatch] — runs subclass applyBid()
                auction.applyBid(savedBid);

                boolean extended = extendIfSniped(auction, now);
                List<EmittedBid> extraBids = new ArrayList<>();
                List<MaxReachedNotice> maxNotices = new ArrayList<>();

                if (auction instanceof EnglishAuction english) {
                    resolveAutoBidsAfterManualBid(english, bidder.getId(), previousPrice, now, extraBids, maxNotices);
                    if (!extraBids.isEmpty()) {
                        extended |= extendIfSniped(auction, now);
                    }
                }

                auctionRepository.save(auction);
                long bidCount = bidRepository.countByAuctionId(auctionId);

                return new BidOutcome(
                        savedBid,
                        auction.getTitle(),
                        auction.getCurrentPrice(),
                        auction.getEndTime(),
                        auction.isBidVisible(),
                        previousLeaderId,
                        bidCount,
                        extended,
                        extraBids,
                        maxNotices
                );
            });
        }

        if (outcome == null) {
            throw new IllegalStateException("Bid transaction did not complete.");
        }

        publishOutcome(auctionId, bidder.getId(), bidder.getName(), amount, outcome, true);
        return BidResponse.from(outcome.primaryBid(), bidder.getName());
    }

    public AutoBidResponse configureAutoBid(Long auctionId, User bidder, BigDecimal rawMaxAmount) {
        if (bidder.getRole() == Role.ADMIN) {
            throw new UnauthorizedActionException("Admins cannot place bids.");
        }

        BigDecimal maxAmount = rawMaxAmount.setScale(AuctionConstants.MONEY_SCALE, RoundingMode.HALF_UP);
        enforceMaximumBid(maxAmount);
        Object lock = lockRegistry.lockFor(auctionId);

        AutoBidTxResult txResult;
        synchronized (lock) {
            txResult = transactionTemplate.execute(status -> {
                Auction auction = auctionRepository.findById(auctionId)
                        .orElseThrow(() -> new AuctionNotFoundException("Auction not found."));

                if (!(auction instanceof EnglishAuction english)) {
                    throw new InvalidBidException("Auto-bid is only available on English auctions.");
                }

                Instant now = Instant.now();
                activateIfDue(auction, now);
                if (!auction.canAcceptBids(now)) {
                    throw new AuctionClosedException("This auction is not currently open for bidding.");
                }

                BigDecimal minNext = minimumNextFor(english);
                boolean alreadyLeading = bidder.getId().equals(english.getHighestBidderId());
                if (!alreadyLeading && maxAmount.compareTo(minNext) < 0) {
                    throw new InvalidBidException("Auto-bid maximum must be at least ₹" + minNext.toPlainString());
                }
                if (alreadyLeading && maxAmount.compareTo(english.getCurrentPrice()) < 0) {
                    throw new InvalidBidException("Auto-bid maximum cannot be lower than your current winning bid.");
                }

                AutoBid autoBid = autoBidRepository.findByAuctionIdAndUserId(auctionId, bidder.getId())
                        .orElseGet(() -> new AutoBid(auctionId, bidder.getId(), maxAmount));
                autoBid.setMaxAmount(maxAmount);
                autoBidRepository.save(autoBid);

                if (alreadyLeading) {
                    return new AutoBidTxResult(autoBid, null);
                }

                Long previousLeaderId = english.getHighestBidderId();
                List<AutoBid> contenders = autoBidRepository.findByAuctionIdOrderByCreatedAtAscIdAsc(auctionId).stream()
                        .filter(ab -> ab.getMaxAmount().compareTo(minNext) >= 0)
                        .sorted(Comparator.comparing(AutoBid::getMaxAmount).reversed()
                                .thenComparing(AutoBid::getCreatedAt)
                                .thenComparing(AutoBid::getId))
                        .toList();

                if (contenders.isEmpty()) {
                    return new AutoBidTxResult(autoBid, null);
                }

                List<EmittedBid> generatedBids = new ArrayList<>();
                List<MaxReachedNotice> maxNotices = new ArrayList<>();
                AutoBid winner = contenders.get(0);

                if (winner.getUserId().equals(english.getHighestBidderId())) {
                    if (winner.getMaxAmount().compareTo(maxAmount) == 0) {
                        if (winner.getMaxAmount().compareTo(english.getCurrentPrice()) > 0) {
                            Bid tieBid = saveEnglishBid(english, winner.getUserId(), winner.getMaxAmount());
                            generatedBids.add(new EmittedBid(tieBid, previousLeaderId, english.getCurrentPrice()));
                        }
                        maxNotices.add(new MaxReachedNotice(bidder.getId(), maxAmount));
                    } else {
                        Bid challengerBid = saveEnglishBid(english, bidder.getId(), maxAmount);
                        generatedBids.add(new EmittedBid(challengerBid, previousLeaderId, maxAmount));
                        BigDecimal counterTarget = maxAmount.add(english.getMinIncrement()).min(winner.getMaxAmount());
                        Bid counterBid = saveEnglishBid(english, winner.getUserId(), counterTarget);
                        generatedBids.add(new EmittedBid(counterBid, bidder.getId(), counterTarget));
                        maxNotices.add(new MaxReachedNotice(bidder.getId(), maxAmount));
                    }
                } else {
                    AutoBid runnerUp = contenders.size() > 1 ? contenders.get(1) : null;
                    BigDecimal target;
                    if (runnerUp == null) {
                        target = minNext;
                    } else if (winner.getMaxAmount().compareTo(runnerUp.getMaxAmount()) == 0) {
                        target = winner.getMaxAmount();
                    } else {
                        target = runnerUp.getMaxAmount().add(english.getMinIncrement()).min(winner.getMaxAmount());
                    }
                    Bid winningBid = saveEnglishBid(english, winner.getUserId(), target);
                    generatedBids.add(new EmittedBid(winningBid, previousLeaderId, english.getCurrentPrice()));

                    for (int i = 1; i < contenders.size(); i++) {
                        AutoBid eclipsed = contenders.get(i);
                        maxNotices.add(new MaxReachedNotice(eclipsed.getUserId(), eclipsed.getMaxAmount()));
                    }
                }

                boolean extended = !generatedBids.isEmpty() && extendIfSniped(english, now);
                auctionRepository.save(english);
                long bidCount = bidRepository.countByAuctionId(auctionId);

                Bid lastBid = generatedBids.isEmpty() ? null : generatedBids.get(generatedBids.size() - 1).bid();
                BidOutcome outcome = lastBid == null ? null : new BidOutcome(
                        lastBid,
                        english.getTitle(),
                        english.getCurrentPrice(),
                        english.getEndTime(),
                        true,
                        previousLeaderId,
                        bidCount,
                        extended,
                        generatedBids,
                        maxNotices
                );
                return new AutoBidTxResult(autoBid, outcome);
            });
        }

        if (txResult != null && txResult.outcome() != null) {
            publishOutcome(auctionId, null, null, null, txResult.outcome(), false);
        }

        AutoBid saved = txResult.autoBid();
        return new AutoBidResponse(auctionId, saved.getMaxAmount(), true, saved.getUpdatedAt());
    }

    public AutoBidResponse cancelAutoBid(Long auctionId, User bidder) {
        if (bidder.getRole() == Role.ADMIN) {
            throw new UnauthorizedActionException("Admins cannot manage auto-bids.");
        }
        Object lock = lockRegistry.lockFor(auctionId);
        synchronized (lock) {
            transactionTemplate.executeWithoutResult(status -> autoBidRepository.deleteByAuctionIdAndUserId(auctionId, bidder.getId()));
        }
        return new AutoBidResponse(auctionId, null, false, Instant.now());
    }

    private void resolveAutoBidsAfterManualBid(
            EnglishAuction english,
            Long incomingBidderId,
            BigDecimal previousPrice,
            Instant now,
            List<EmittedBid> extraBids,
            List<MaxReachedNotice> maxNotices
    ) {
        BigDecimal minNext = minimumNextFor(english);
        List<AutoBid> allAutoBids = autoBidRepository.findByAuctionIdOrderByCreatedAtAscIdAsc(english.getId());
        if (allAutoBids.isEmpty()) return;

        List<AutoBid> challengers = new ArrayList<>();
        for (AutoBid ab : allAutoBids) {
            if (ab.getUserId().equals(incomingBidderId)) {
                continue;
            }
            if (ab.getMaxAmount().compareTo(minNext) >= 0) {
                challengers.add(ab);
            } else if (ab.getMaxAmount().compareTo(previousPrice) >= 0) {
                maxNotices.add(new MaxReachedNotice(ab.getUserId(), ab.getMaxAmount()));
            }
        }

        if (challengers.isEmpty()) return;

        challengers.sort(Comparator.comparing(AutoBid::getMaxAmount).reversed()
                .thenComparing(AutoBid::getCreatedAt)
                .thenComparing(AutoBid::getId));

        AutoBid top = challengers.get(0);
        AutoBid runnerUp = challengers.size() > 1 ? challengers.get(1) : null;

        BigDecimal target;
        if (runnerUp == null) {
            target = minNext;
        } else if (top.getMaxAmount().compareTo(runnerUp.getMaxAmount()) == 0) {
            target = top.getMaxAmount();
        } else {
            target = runnerUp.getMaxAmount().add(english.getMinIncrement()).min(top.getMaxAmount());
        }

        Long priorLeader = english.getHighestBidderId();
        Bid proxyBid = saveEnglishBid(english, top.getUserId(), target);
        extraBids.add(new EmittedBid(proxyBid, priorLeader, english.getCurrentPrice()));

        for (int i = 1; i < challengers.size(); i++) {
            AutoBid eclipsed = challengers.get(i);
            maxNotices.add(new MaxReachedNotice(eclipsed.getUserId(), eclipsed.getMaxAmount()));
        }
    }

    private Bid saveEnglishBid(EnglishAuction english, Long bidderId, BigDecimal amount) {
        enforceMaximumBid(amount);
        Bid bid = new Bid(english.getId(), bidderId, amount);
        Bid saved = bidRepository.save(bid);
        english.applyBid(saved);
        return saved;
    }

    private void enforceMaximumBid(BigDecimal amount) {
        if (amount == null || amount.compareTo(maximumBidAmount) > 0) {
            throw new InvalidBidException("The maximum allowed bid is " + CurrencyFormatter.formatInr(maximumBidAmount) + ".");
        }
    }

    private BigDecimal minimumNextFor(EnglishAuction english) {
        if (english.getHighestBidderId() == null) {
            return english.getStartPrice();
        }
        return english.getCurrentPrice().add(english.getMinIncrement());
    }

    private void activateIfDue(Auction auction, Instant now) {
        if (auction.getStatus() == AuctionStatus.SCHEDULED && !now.isBefore(auction.getStartTime()) && now.isBefore(auction.getEndTime())) {
            auction.setStatus(AuctionStatus.LIVE);
        }
    }

    private boolean extendIfSniped(Auction auction, Instant now) {
        if (auction instanceof EnglishAuction) {
            long secondsLeft = Duration.between(now, auction.getEndTime()).getSeconds();
            if (secondsLeft >= 0 && secondsLeft <= AuctionConstants.SNIPE_WINDOW_SECONDS) {
                auction.setEndTime(auction.getEndTime().plusSeconds(AuctionConstants.SNIPE_EXTENSION_MINUTES * 60L));
                return true;
            }
        }
        return false;
    }

    private void publishOutcome(
            Long auctionId,
            Long primaryBidderId,
            String primaryBidderName,
            BigDecimal primaryAmount,
            BidOutcome outcome,
            boolean includePrimary
    ) {
        auctionService.evictCache(auctionId);
        long runningCount = outcome.bidCount() - outcome.extraBids().size();

        if (includePrimary) {
            Metrics.incrementBids();
            log.info(AuditLogFormatter.formatBidEvent(auctionId, primaryBidderId, primaryAmount, "ACCEPTED"));
            eventPublisher.publishBidPlaced(
                    auctionId,
                    outcome.auctionTitle(),
                    outcome.extraBids().isEmpty() ? outcome.currentPrice() : outcome.primaryBid().getAmount(),
                    Math.max(1L, runningCount),
                    primaryBidderId,
                    primaryBidderName,
                    outcome.primaryBid().getPlacedAt(),
                    outcome.visible()
            );
            if (outcome.visible()
                    && outcome.previousLeaderId() != null
                    && !outcome.previousLeaderId().equals(primaryBidderId)) {
                notificationService.notify(
                        outcome.previousLeaderId(),
                        NotificationType.OUTBID,
                        auctionId,
                        outcome.auctionTitle(),
                        CurrencyFormatter.formatIndianNumber(outcome.primaryBid().getAmount())
                );
            }
        }

        for (int i = 0; i < outcome.extraBids().size(); i++) {
            EmittedBid extra = outcome.extraBids().get(i);
            Metrics.incrementBids();
            String bidderName = userRepository.findById(extra.bid().getBidderId())
                    .map(User::getName)
                    .orElse("Auto-bidder");
            log.info(AuditLogFormatter.formatBidEvent(auctionId, extra.bid().getBidderId(), extra.bid().getAmount(), "AUTO_ACCEPTED"));
            eventPublisher.publishBidPlaced(
                    auctionId,
                    outcome.auctionTitle(),
                    extra.resultingPrice(),
                    includePrimary ? runningCount + i + 1 : outcome.bidCount() - outcome.extraBids().size() + i + 1,
                    extra.bid().getBidderId(),
                    bidderName,
                    extra.bid().getPlacedAt(),
                    true
            );
            if (extra.previousLeaderId() != null && !extra.previousLeaderId().equals(extra.bid().getBidderId())) {
                notificationService.notify(
                        extra.previousLeaderId(),
                        NotificationType.OUTBID,
                        auctionId,
                        outcome.auctionTitle(),
                        CurrencyFormatter.formatIndianNumber(extra.resultingPrice())
                );
            }
        }

        if (outcome.extended()) {
            eventPublisher.publishExtended(auctionId, outcome.newEndTime());
        }

        Set<Long> notifiedMaxUsers = new LinkedHashSet<>();
        for (MaxReachedNotice notice : outcome.maxNotices()) {
            if (notifiedMaxUsers.add(notice.userId())) {
                notificationService.notifyCustom(
                        notice.userId(),
                        NotificationType.OUTBID,
                        auctionId,
                        String.format("Your auto-bid maximum of ₹%s on %s was reached.",
                                CurrencyFormatter.formatIndianNumber(notice.maxAmount()), outcome.auctionTitle())
                );
            }
        }
    }

    private record EmittedBid(Bid bid, Long previousLeaderId, BigDecimal resultingPrice) {}
    private record MaxReachedNotice(Long userId, BigDecimal maxAmount) {}
    private record AutoBidTxResult(AutoBid autoBid, BidOutcome outcome) {}

    private record BidOutcome(
            Bid primaryBid,
            String auctionTitle,
            BigDecimal currentPrice,
            Instant newEndTime,
            boolean visible,
            Long previousLeaderId,
            long bidCount,
            boolean extended,
            List<EmittedBid> extraBids,
            List<MaxReachedNotice> maxNotices
    ) {}
}
