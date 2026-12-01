package com.bidglass;

import com.bidglass.domain.EnglishAuction;
import com.bidglass.domain.Notification;
import com.bidglass.domain.User;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.Role;
import com.bidglass.repository.AuctionRepository;
import com.bidglass.repository.AutoBidRepository;
import com.bidglass.repository.BidRepository;
import com.bidglass.repository.NotificationRepository;
import com.bidglass.repository.UserRepository;
import com.bidglass.service.BidService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "BIDGLASS_MAX_BID_AMOUNT=1000000.00")
@ActiveProfiles("test")
class AutoBidTest {

    @Autowired
    private BidService bidService;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BidRepository bidRepository;

    @Autowired
    private AutoBidRepository autoBidRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    private EnglishAuction createLiveEnglishAuction(User admin) {
        EnglishAuction a = new EnglishAuction();
        a.setTitle("AutoBid Lot " + System.nanoTime());
        a.setDescription("Testing proxy bidding rules");
        a.setCategory("Gadgets");
        a.setStartPrice(new BigDecimal("1000.00"));
        a.setCurrentPrice(new BigDecimal("1000.00"));
        a.setMinIncrement(new BigDecimal("100.00"));
        a.setStartTime(Instant.now().minus(5, ChronoUnit.MINUTES));
        a.setEndTime(Instant.now().plus(30, ChronoUnit.MINUTES));
        a.setStatus(AuctionStatus.LIVE);
        a.setCreatedById(admin.getId());
        return (EnglishAuction) auctionRepository.save(a);
    }

    @Test
    void manualBidAndAutoBidCeilingRespectConfiguredMaximum() {
        User admin = userRepository.save(new User("Admin", "ab-limit-adm-" + System.nanoTime() + "@test.local", "hash", Role.ADMIN));
        User bidder = userRepository.save(new User("Limit Bidder", "ab-limit-user-" + System.nanoTime() + "@test.local", "hash", Role.USER));
        EnglishAuction auction = createLiveEnglishAuction(admin);

        assertThrows(com.bidglass.exception.InvalidBidException.class,
                () -> bidService.placeBid(auction.getId(), bidder, new BigDecimal("1000000.01")));
        assertEquals(0, bidRepository.countByAuctionId(auction.getId()));
        assertThrows(com.bidglass.exception.InvalidBidException.class,
                () -> bidService.configureAutoBid(auction.getId(), bidder, new BigDecimal("1000000.01")));
        assertTrue(autoBidRepository.findByAuctionIdAndUserId(auction.getId(), bidder.getId()).isEmpty());

        bidService.placeBid(auction.getId(), bidder, new BigDecimal("1000000.00"));
        bidService.configureAutoBid(auction.getId(), bidder, new BigDecimal("1000000.00"));
        assertEquals(0, new BigDecimal("1000000.00").compareTo(
                ((EnglishAuction) auctionRepository.findById(auction.getId()).orElseThrow()).getCurrentPrice()));
    }

    @Test
    void autoBidCountersManualChallengerAtMinimumIncrement() {
        User admin = userRepository.save(new User("Admin", "ab-adm1-" + System.nanoTime() + "@test.local", "hash", Role.ADMIN));
        User userA = userRepository.save(new User("Alice", "ab-a1-" + System.nanoTime() + "@test.local", "hash", Role.USER));
        User userB = userRepository.save(new User("Bob", "ab-b1-" + System.nanoTime() + "@test.local", "hash", Role.USER));
        EnglishAuction auction = createLiveEnglishAuction(admin);

        bidService.configureAutoBid(auction.getId(), userA, new BigDecimal("2000.00"));
        EnglishAuction afterSet = (EnglishAuction) auctionRepository.findById(auction.getId()).orElseThrow();
        assertEquals(userA.getId(), afterSet.getHighestBidderId());
        assertEquals(0, new BigDecimal("1000.00").compareTo(afterSet.getCurrentPrice()));

        bidService.placeBid(auction.getId(), userB, new BigDecimal("1200.00"));
        EnglishAuction afterManual = (EnglishAuction) auctionRepository.findById(auction.getId()).orElseThrow();
        assertEquals(userA.getId(), afterManual.getHighestBidderId());
        assertEquals(0, new BigDecimal("1300.00").compareTo(afterManual.getCurrentPrice()));
    }

    @Test
    void competingAutoBidsResolveHighestAndTieGoesToEarliest() throws InterruptedException {
        User admin = userRepository.save(new User("Admin", "ab-adm2-" + System.nanoTime() + "@test.local", "hash", Role.ADMIN));
        User userA = userRepository.save(new User("Alice", "ab-a2-" + System.nanoTime() + "@test.local", "hash", Role.USER));
        User userB = userRepository.save(new User("Bob", "ab-b2-" + System.nanoTime() + "@test.local", "hash", Role.USER));
        EnglishAuction auction = createLiveEnglishAuction(admin);

        // User A configures earlier auto-bid of 1800
        bidService.configureAutoBid(auction.getId(), userA, new BigDecimal("1800.00"));
        Thread.sleep(15);
        // User B configures same max 1800 -> tie goes to User A at 1800
        bidService.configureAutoBid(auction.getId(), userB, new BigDecimal("1800.00"));

        EnglishAuction afterTie = (EnglishAuction) auctionRepository.findById(auction.getId()).orElseThrow();
        assertEquals(userA.getId(), afterTie.getHighestBidderId());
        assertEquals(0, new BigDecimal("1800.00").compareTo(afterTie.getCurrentPrice()));

        // Now User B raises max to 2200 -> User B wins at 1900 (1800 + 100)
        bidService.configureAutoBid(auction.getId(), userB, new BigDecimal("2200.00"));
        EnglishAuction afterRaise = (EnglishAuction) auctionRepository.findById(auction.getId()).orElseThrow();
        assertEquals(userB.getId(), afterRaise.getHighestBidderId());
        assertEquals(0, new BigDecimal("1900.00").compareTo(afterRaise.getCurrentPrice()));
    }

    @Test
    void autoBidStopsAtMaxAndNotifiesUserWhenExceeded() {
        User admin = userRepository.save(new User("Admin", "ab-adm3-" + System.nanoTime() + "@test.local", "hash", Role.ADMIN));
        User userA = userRepository.save(new User("Alice", "ab-a3-" + System.nanoTime() + "@test.local", "hash", Role.USER));
        User userB = userRepository.save(new User("Bob", "ab-b3-" + System.nanoTime() + "@test.local", "hash", Role.USER));
        EnglishAuction auction = createLiveEnglishAuction(admin);

        bidService.configureAutoBid(auction.getId(), userA, new BigDecimal("1400.00"));
        bidService.placeBid(auction.getId(), userB, new BigDecimal("1600.00"));

        EnglishAuction updated = (EnglishAuction) auctionRepository.findById(auction.getId()).orElseThrow();
        assertEquals(userB.getId(), updated.getHighestBidderId());
        assertEquals(0, new BigDecimal("1600.00").compareTo(updated.getCurrentPrice()));

        List<Notification> notices = notificationRepository.findByUserIdOrderByCreatedAtDesc(userA.getId(), PageRequest.of(0, 10)).getContent();
        assertTrue(notices.stream().anyMatch(n -> n.getMessage().contains("auto-bid maximum")),
                "User A should be notified that their auto-bid maximum was reached");
    }
}
