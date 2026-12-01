package com.bidglass.service;

import com.bidglass.contract.Biddable;
import com.bidglass.domain.Auction;
import com.bidglass.domain.AutoBid;
import com.bidglass.domain.Bid;
import com.bidglass.domain.EnglishAuction;
import com.bidglass.domain.User;
import com.bidglass.domain.Watch;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.AuctionType;
import com.bidglass.dto.AuctionDtos.*;
import com.bidglass.exception.AuctionNotFoundException;
import com.bidglass.repository.AuctionRepository;
import com.bidglass.repository.AuctionSpecifications;
import com.bidglass.repository.AutoBidRepository;
import com.bidglass.repository.BidRepository;
import com.bidglass.repository.UserRepository;
import com.bidglass.repository.WatchRepository;
import com.bidglass.util.TimedCache;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

/**
 * Query and projection service for auctions, bid histories, and user bid summaries.
 * // CONCEPT [P5: Generics, Collections] — uses TimedCache, ArrayList, HashMap, TreeMap, HashSet, TreeSet
 */
@Service
public class AuctionService {

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final UserRepository userRepository;
    private final WatchRepository watchRepository;
    private final AutoBidRepository autoBidRepository;

    // CONCEPT [P5: Generic class <K, V>] — TimedCache caches public auction snapshots for 5 seconds
    private final TimedCache<Long, AuctionDetailResponse> detailCache = new TimedCache<>(5000L);
    private final TimedCache<String, List<PlatformLeaderboardEntry>> leaderboardCache = new TimedCache<>(5000L);
    // CONCEPT [P5: Generic class <K, V>] — caches trending snapshots by requested result limit
    private final TimedCache<String, List<AuctionSummaryResponse>> trendingCache = new TimedCache<>(5000L);

    public AuctionService(AuctionRepository auctionRepository,
                          BidRepository bidRepository,
                          UserRepository userRepository,
                          WatchRepository watchRepository,
                          AutoBidRepository autoBidRepository) {
        this.auctionRepository = auctionRepository;
        this.bidRepository = bidRepository;
        this.userRepository = userRepository;
        this.watchRepository = watchRepository;
        this.autoBidRepository = autoBidRepository;
    }

    public void evictCache(Long auctionId) {
        detailCache.clear();
        leaderboardCache.clear();
        trendingCache.clear();
    }

    public Page<AuctionSummaryResponse> listAuctions(String q, String category, String statusFilter, int page, int size) {
        return listAuctions(q, category, statusFilter, "ending", page, size);
    }

    public Page<AuctionSummaryResponse> listAuctions(String q, String category, String statusFilter, String sortKey, int page, int size) {
        return listAuctions(q, category, statusFilter, sortKey, page, size, false);
    }

    public Page<AuctionSummaryResponse> listAuctions(String q, String category, String statusFilter, String sortKey, int page, int size, boolean includeHidden) {
        String cleanQ = (q == null || q.isBlank()) ? null : q.trim();
        String cleanCat = (category == null || category.isBlank() || "All".equalsIgnoreCase(category)) ? null : category.trim();

        Sort sort = switch (sortKey == null ? "ending" : sortKey) {
            case "newest" -> Sort.by("startTime").descending();
            case "price" -> Sort.by("currentPrice").ascending();
            default -> "ENDED".equalsIgnoreCase(statusFilter)
                    ? Sort.by("endTime").descending()
                    : Sort.by("endTime").ascending();
        };

        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)), sort);

        if ("ENDING_SOON".equalsIgnoreCase(statusFilter)) {
            Instant threshold = Instant.now().plusSeconds(1800);
            List<Auction> endingSoon = auctionRepository.findEndingSoon(AuctionStatus.LIVE, threshold);
            // Filter in-memory by q/category for ending soon
            List<AuctionSummaryResponse> filtered = new ArrayList<>();
            for (Auction a : endingSoon) {
                if (cleanQ != null && !a.getTitle().toLowerCase().contains(cleanQ.toLowerCase())) continue;
                if (cleanCat != null && !a.getCategory().equalsIgnoreCase(cleanCat)) continue;
                filtered.add(toSummary(a));
            }
            filtered.sort(summaryComparator(sortKey));
            int start = Math.min(filtered.size(), Math.max(0, page) * pageable.getPageSize());
            int end = Math.min(filtered.size(), start + pageable.getPageSize());
            return new org.springframework.data.domain.PageImpl<>(filtered.subList(start, end), pageable, filtered.size());
        }

        AuctionStatus status = null;
        if (statusFilter != null && !statusFilter.isBlank() && !"ALL".equalsIgnoreCase(statusFilter)) {
            status = AuctionStatus.valueOf(statusFilter.toUpperCase());
        }

        if ("bids".equalsIgnoreCase(sortKey)) {
            List<Auction> all = auctionRepository.findAll(AuctionSpecifications.search(cleanQ, cleanCat, status, includeHidden), Pageable.unpaged()).getContent();
            List<AuctionSummaryResponse> mapped = new ArrayList<>(all.stream().map(this::toSummary).toList());
            mapped.sort(summaryComparator("bids"));
            int start = Math.min(mapped.size(), Math.max(0, page) * pageable.getPageSize());
            int end = Math.min(mapped.size(), start + pageable.getPageSize());
            return new org.springframework.data.domain.PageImpl<>(mapped.subList(start, end), pageable, mapped.size());
        }

        return auctionRepository.findAll(AuctionSpecifications.search(cleanQ, cleanCat, status, includeHidden), pageable)
                .map(this::toSummary);
    }

    public void ensureVisibleToUser(Long auctionId, User currentUser) {
        requireVisibleToUser(auctionId, currentUser);
    }

    private Auction requireVisibleToUser(Long auctionId, User currentUser) {
        Auction auction = auctionRepository.findById(auctionId)
                .orElseThrow(() -> new AuctionNotFoundException("Auction not found."));
        if (auction.isHiddenFromPublic()
                && (currentUser == null || currentUser.getRole() != com.bidglass.domain.enums.Role.ADMIN)) {
            throw new AuctionNotFoundException("Auction not found.");
        }
        return auction;
    }

    public AuctionSummaryResponse toSummary(Auction a) {
        long count = bidRepository.countByAuctionId(a.getId());
        String winnerName = null;
        if (a.getWinnerId() != null) {
            winnerName = userRepository.findById(a.getWinnerId())
                    .map(u -> maskName(u.getName()))
                    .orElse(null);
        }
        return AuctionSummaryResponse.from(a, count, winnerName);
    }

    private Comparator<AuctionSummaryResponse> summaryComparator(String sortKey) {
        return switch (sortKey == null ? "ending" : sortKey) {
            case "newest" -> Comparator.comparing(AuctionSummaryResponse::startTime).reversed();
            case "price" -> Comparator.comparing(AuctionSummaryResponse::currentPrice);
            case "bids" -> Comparator.comparingLong(AuctionSummaryResponse::bidCount).reversed();
            default -> Comparator.comparing(AuctionSummaryResponse::endTime);
        };
    }

    private String maskName(String fullName) {
        if (fullName == null || fullName.isBlank()) return "Winner";
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) return parts[0];
        return parts[0] + " " + parts[parts.length - 1].charAt(0) + ".";
    }

    public AuctionDetailResponse getAuctionDetail(Long auctionId, User currentUser) {
        Auction auction = requireVisibleToUser(auctionId, currentUser);

        List<Bid> bids = bidRepository.findByAuctionIdOrderByAmountDesc(auctionId);
        AuctionType type = (auction instanceof EnglishAuction) ? AuctionType.ENGLISH : AuctionType.SEALED_BID;

        boolean visible = auction.isBidVisible() || auction.hasEnded();

        // CONCEPT [P5: HashSet] — tracks unique bidder IDs for this auction
        Set<Long> uniqueBidderIds = new HashSet<>();
        BigDecimal mySealedBid = null;

        // CONCEPT [P5: HashMap] — maps bidderId -> highest bid & count for leaderboard assembly
        Map<Long, BigDecimal> bestByBidder = new HashMap<>();
        Map<Long, Integer> countByBidder = new HashMap<>();

        for (Bid b : bids) {
            uniqueBidderIds.add(b.getBidderId());
            if (currentUser != null && b.getBidderId().equals(currentUser.getId())) {
                if (mySealedBid == null || b.getAmount().compareTo(mySealedBid) > 0) {
                    mySealedBid = b.getAmount();
                }
            }
            bestByBidder.merge(b.getBidderId(), b.getAmount(), BigDecimal::max);
            countByBidder.merge(b.getBidderId(), 1, Integer::sum);
        }

        // Lookup user names cleanly
        Map<Long, String> userNames = resolveUserNames(uniqueBidderIds);
        String winnerName = auction.getWinnerId() != null
                ? userRepository.findById(auction.getWinnerId()).map(u -> maskName(u.getName())).orElse("Winner")
                : null;

        // CONCEPT [P5: TreeSet] — sorted leaderboard ordered by highestBid descending
        TreeSet<LeaderboardEntry> sortedLeaderboard = new TreeSet<>(
                Comparator.comparing(LeaderboardEntry::highestBid).reversed()
                        .thenComparing(LeaderboardEntry::bidderId)
        );
        if (visible) {
            for (Long uid : uniqueBidderIds) {
                sortedLeaderboard.add(new LeaderboardEntry(
                        uid,
                        userNames.getOrDefault(uid, "Bidder #" + uid),
                        bestByBidder.get(uid),
                        countByBidder.get(uid)
                ));
            }
        }

        BigDecimal displayPrice = visible ? auction.getCurrentPrice() : auction.getStartPrice();
        BigDecimal minNextBid;
        if (type == AuctionType.ENGLISH) {
            minNextBid = (auction.getHighestBidderId() == null)
                    ? auction.getStartPrice()
                    // CONCEPT [P2: Interface static method] — Biddable.minimumNext computes next valid bid
                    : Biddable.minimumNext(auction.getCurrentPrice(), auction.getMinIncrement());
        } else {
            minNextBid = (mySealedBid != null) ? mySealedBid.add(BigDecimal.ONE) : auction.getStartPrice();
        }

        BigDecimal myAutoBid = null;
        boolean watching = false;
        boolean remindOnStart = false;
        if (currentUser != null) {
            myAutoBid = autoBidRepository.findByAuctionIdAndUserId(auctionId, currentUser.getId())
                    .map(AutoBid::getMaxAmount)
                    .orElse(null);
            Optional<Watch> watch = watchRepository.findByUserIdAndAuctionId(currentUser.getId(), auctionId);
            watching = watch.isPresent();
            remindOnStart = watch.map(Watch::isRemindOnStart).orElse(false);
        }

        return new AuctionDetailResponse(
                auction.getId(),
                auction.getTitle(),
                auction.getDescription(),
                auction.getCategory(),
                type,
                auction.getStatus(),
                auction.getImageUrl(),
                auction.getStartPrice(),
                auction.getMinIncrement(),
                displayPrice,
                minNextBid,
                auction.getStartTime(),
                auction.getEndTime(),
                bids.size(),
                uniqueBidderIds.size(),
                visible ? auction.getHighestBidderId() : null,
                auction.getWinnerId(),
                winnerName,
                mySealedBid,
                myAutoBid,
                watching,
                remindOnStart,
                new ArrayList<>(sortedLeaderboard)
        );
    }

    public BidListResponse getBidsForAuction(Long auctionId) {
        return getBidsForAuction(auctionId, null);
    }

    public BidListResponse getBidsForAuction(Long auctionId, User currentUser) {
        Auction auction = requireVisibleToUser(auctionId, currentUser);

        List<Bid> bids = bidRepository.findByAuctionIdOrderByAmountDesc(auctionId);
        boolean visible = auction.isBidVisible() || auction.hasEnded();

        if (!visible) {
            return new BidListResponse(false, bids.size(), List.of(), List.of(), null, null);
        }

        // CONCEPT [P5: TreeMap] — groups bids by amount in descending order
        TreeMap<BigDecimal, List<Bid>> bidsByAmount = new TreeMap<>();
        Set<Long> bidderIds = new HashSet<>();
        for (Bid b : bids) {
            bidderIds.add(b.getBidderId());
            bidsByAmount.computeIfAbsent(b.getAmount(), k -> new ArrayList<>()).add(b);
        }

        Map<Long, String> names = resolveUserNames(bidderIds);
        // CONCEPT [P5: ArrayList] — collect DTOs in sorted order
        List<BidResponse> responses = new ArrayList<>();
        for (List<Bid> group : bidsByAmount.descendingMap().values()) {
            for (Bid b : group) {
                responses.add(BidResponse.from(b, names.getOrDefault(b.getBidderId(), "Bidder #" + b.getBidderId())));
            }
        }

        List<PricePoint> priceSeries = bids.stream()
                .sorted(Comparator.comparing(Bid::getPlacedAt).thenComparing(Bid::getId))
                .map(b -> new PricePoint(b.getAmount(), b.getPlacedAt()))
                .toList();

        // CONCEPT [P5: TreeMap] — floorEntry and lastEntry expose the visible bid range without rescanning the map
        Map.Entry<BigDecimal, List<Bid>> atOrBelowPrice = bidsByAmount.floorEntry(auction.getCurrentPrice());
        Map.Entry<BigDecimal, List<Bid>> lastEntry = bidsByAmount.lastEntry();
        BigDecimal lowestAmount = bidsByAmount.isEmpty() ? null : bidsByAmount.firstEntry().getKey();
        BigDecimal highestAmount = lastEntry == null ? null
                : (lastEntry.getKey().compareTo(auction.getCurrentPrice()) <= 0
                    ? lastEntry.getKey() : atOrBelowPrice == null ? null : atOrBelowPrice.getKey());
        return new BidListResponse(true, bids.size(), responses, priceSeries, lowestAmount, highestAmount);
    }

    public List<AuctionSummaryResponse> getRelatedAuctions(Long auctionId) {
        return getRelatedAuctions(auctionId, null);
    }

    public List<AuctionSummaryResponse> getRelatedAuctions(Long auctionId, User currentUser) {
        Auction auction = requireVisibleToUser(auctionId, currentUser);
        return auctionRepository.findAll(AuctionSpecifications.search(null, auction.getCategory(), AuctionStatus.LIVE), PageRequest.of(0, 8, Sort.by("endTime").ascending()))
                .getContent()
                .stream()
                .filter(candidate -> !candidate.getId().equals(auctionId))
                .limit(4)
                .map(this::toSummary)
                .toList();
    }

    public List<AuctionSummaryResponse> getTrendingAuctions(int requestedLimit) {
        int limit = Math.max(1, Math.min(requestedLimit, 20));
        String cacheKey = "limit:" + limit;
        trendingCache.evictExpired();
        List<AuctionSummaryResponse> cached = trendingCache.get(cacheKey);
        if (cached != null) return cached;

        List<Auction> liveAuctions = auctionRepository.findAll().stream()
                .filter(auction -> auction.getStatus() == AuctionStatus.LIVE)
                .toList();
        Set<Long> liveIds = new HashSet<>();
        liveAuctions.forEach(auction -> liveIds.add(auction.getId()));
        Map<Long, Long> watcherCounts = new HashMap<>();
        for (Watch watch : watchRepository.findAll()) {
            if (liveIds.contains(watch.getAuctionId())) {
                watcherCounts.merge(watch.getAuctionId(), 1L, Long::sum);
            }
        }

        List<Auction> ranked = new ArrayList<>(liveAuctions);
        ranked.sort(Comparator
                .comparingLong((Auction auction) -> bidRepository.countByAuctionId(auction.getId())
                        + watcherCounts.getOrDefault(auction.getId(), 0L)).reversed()
                .thenComparing(Auction::getEndTime)
                .thenComparing(Auction::getId));
        List<AuctionSummaryResponse> result = ranked.stream().limit(limit).map(this::toSummary).toList();
        trendingCache.put(cacheKey, result);
        return result;
    }

    public List<PlatformLeaderboardEntry> getGlobalLeaderboard() {
        List<PlatformLeaderboardEntry> cached = leaderboardCache.get("global");
        if (cached != null) {
            return cached;
        }

        List<User> nonBotUsers = userRepository.findAll().stream()
                .filter(u -> !u.isAdmin() && !u.isBot())
                .toList();

        Map<Long, User> eligible = new HashMap<>();
        Map<Long, Long> wins = new HashMap<>();
        Map<Long, BigDecimal> spent = new HashMap<>();
        Map<Long, Long> bidCounts = new HashMap<>();

        for (User u : nonBotUsers) {
            eligible.put(u.getId(), u);
        }

        for (Auction a : auctionRepository.findAll()) {
            if (a.getStatus() == AuctionStatus.ENDED && a.getWinnerId() != null && eligible.containsKey(a.getWinnerId())) {
                wins.merge(a.getWinnerId(), 1L, Long::sum);
                spent.merge(a.getWinnerId(), a.getCurrentPrice(), BigDecimal::add);
            }
        }

        for (Bid b : bidRepository.findAll()) {
            if (eligible.containsKey(b.getBidderId())) {
                bidCounts.merge(b.getBidderId(), 1L, Long::sum);
            }
        }

        // CONCEPT [P5: HashSet vs TreeSet] — TreeSet with Comparator orders top non-bot bidders by wins, spend, and bid count
        TreeSet<PlatformLeaderboardEntry> ranked = new TreeSet<>(
                Comparator.comparingLong(PlatformLeaderboardEntry::auctionsWon).reversed()
                        .thenComparing(PlatformLeaderboardEntry::totalSpent, Comparator.reverseOrder())
                        .thenComparing(PlatformLeaderboardEntry::totalBids, Comparator.reverseOrder())
                        .thenComparingLong(PlatformLeaderboardEntry::userId)
        );

        for (User u : nonBotUsers) {
            long w = wins.getOrDefault(u.getId(), 0L);
            long bc = bidCounts.getOrDefault(u.getId(), 0L);
            if (w > 0 || bc > 0) {
                ranked.add(new PlatformLeaderboardEntry(
                        u.getId(),
                        maskName(u.getName()),
                        w,
                        spent.getOrDefault(u.getId(), BigDecimal.ZERO),
                        bc
                ));
            }
        }

        List<PlatformLeaderboardEntry> result = new ArrayList<>(ranked).stream().limit(25).toList();
        leaderboardCache.put("global", result);
        return result;
    }

    public List<MyBidSummaryResponse> getMyBids(Long userId) {
        List<Bid> myBids = bidRepository.findByBidderId(userId);
        Map<Long, BigDecimal> maxBidPerAuction = new HashMap<>();
        for (Bid b : myBids) {
            maxBidPerAuction.merge(b.getAuctionId(), b.getAmount(), BigDecimal::max);
        }

        List<MyBidSummaryResponse> result = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> entry : maxBidPerAuction.entrySet()) {
            Optional<Auction> opt = auctionRepository.findById(entry.getKey());
            if (opt.isEmpty()) continue;

            Auction a = opt.get();
            AuctionType type = (a instanceof EnglishAuction) ? AuctionType.ENGLISH : AuctionType.SEALED_BID;
            BigDecimal myAmount = entry.getValue();
            boolean visible = a.isBidVisible() || a.hasEnded();

            String state;
            if (a.hasEnded()) {
                state = userId.equals(a.getWinnerId()) ? "Won" : "Lost";
            } else if (!visible) {
                state = "Submitted";
            } else {
                state = userId.equals(a.getHighestBidderId()) ? "Winning" : "Outbid";
            }

            result.add(new MyBidSummaryResponse(
                    a.getId(),
                    a.getTitle(),
                    a.getCategory(),
                    a.getImageUrl(),
                    type,
                    a.getStatus(),
                    a.getEndTime(),
                    myAmount,
                    visible ? a.getCurrentPrice() : a.getStartPrice(),
                    state
            ));
        }

        result.sort(Comparator.comparing(MyBidSummaryResponse::endTime));
        return result;
    }

    private Map<Long, String> resolveUserNames(Collection<Long> ids) {
        Map<Long, String> map = new HashMap<>();
        if (ids.isEmpty()) return map;
        for (User u : userRepository.findAllById(ids)) {
            map.put(u.getId(), u.getName());
        }
        return map;
    }
}
