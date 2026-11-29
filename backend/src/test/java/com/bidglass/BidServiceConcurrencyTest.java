package com.bidglass;

import com.bidglass.domain.Bid;
import com.bidglass.domain.EnglishAuction;
import com.bidglass.domain.User;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.Role;
import com.bidglass.repository.AuctionRepository;
import com.bidglass.repository.BidRepository;
import com.bidglass.repository.UserRepository;
import com.bidglass.service.BidService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class BidServiceConcurrencyTest {

    @Autowired
    private BidService bidService;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private BidRepository bidRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void fiftyConcurrentBiddersProduceStrictlyIncreasingBidsAndSingleLeader() throws InterruptedException {
        User creator = userRepository.save(new User("Creator", "creator-" + System.nanoTime() + "@test.local", "hash", Role.ADMIN));

        EnglishAuction auction = new EnglishAuction();
        auction.setTitle("Concurrency Stress Item");
        auction.setDescription("Testing 50 concurrent threads bidding safely");
        auction.setCategory("Gadgets");
        auction.setStartPrice(new BigDecimal("1000.00"));
        auction.setCurrentPrice(new BigDecimal("1000.00"));
        auction.setMinIncrement(new BigDecimal("100.00"));
        auction.setStartTime(Instant.now().minus(5, ChronoUnit.MINUTES));
        auction.setEndTime(Instant.now().plus(30, ChronoUnit.MINUTES));
        auction.setStatus(AuctionStatus.LIVE);
        auction.setCreatedById(creator.getId());
        auction = (EnglishAuction) auctionRepository.save(auction);

        int threads = 50;
        List<User> bidders = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            bidders.add(userRepository.save(new User("Bidder " + i, "bidder-" + i + "-" + System.nanoTime() + "@test.local", "hash", Role.USER)));
        }

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneGate = new CountDownLatch(threads);
        List<BigDecimal> acceptedAmounts = Collections.synchronizedList(new ArrayList<>());

        final Long auctionId = auction.getId();
        for (int i = 0; i < threads; i++) {
            final int idx = i;
            final User bidder = bidders.get(i);
            pool.submit(() -> {
                try {
                    startGate.await();
                    BigDecimal offer = new BigDecimal(1000 + (idx * 100));
                    bidService.placeBid(auctionId, bidder, offer);
                    acceptedAmounts.add(offer);
                } catch (Exception ignored) {
                    // Expected for out-of-order lower bids under synchronized lock
                } finally {
                    doneGate.countDown();
                }
            });
        }

        startGate.countDown();
        assertTrue(doneGate.await(30, TimeUnit.SECONDS));
        pool.shutdown();

        EnglishAuction updated = (EnglishAuction) auctionRepository.findById(auctionId).orElseThrow();
        List<Bid> persistedBids = bidRepository.findByAuctionIdOrderByAmountDesc(auctionId);

        assertFalse(acceptedAmounts.isEmpty(), "At least one bid must succeed");
        assertEquals(acceptedAmounts.size(), persistedBids.size(), "Accepted count must match persisted bids (no lost updates)");
        assertEquals(0, updated.getCurrentPrice().compareTo(persistedBids.get(0).getAmount()), "Current price must match highest persisted bid");
        assertEquals(persistedBids.get(0).getBidderId(), updated.getHighestBidderId(), "Leader must match highest bid");

        // Strictly increasing accepted amounts (ordered desc in persistedBids)
        for (int i = 0; i < persistedBids.size() - 1; i++) {
            assertTrue(persistedBids.get(i).getAmount().compareTo(persistedBids.get(i + 1).getAmount()) > 0,
                    "Bids must be strictly increasing");
        }
    }
}
