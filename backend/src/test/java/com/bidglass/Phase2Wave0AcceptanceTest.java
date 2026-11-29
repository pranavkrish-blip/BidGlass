package com.bidglass;

import com.bidglass.domain.Bid;
import com.bidglass.domain.EnglishAuction;
import com.bidglass.domain.Notification;
import com.bidglass.domain.User;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.NotificationType;
import com.bidglass.domain.enums.Role;
import com.bidglass.repository.AuctionRepository;
import com.bidglass.repository.AutoBidRepository;
import com.bidglass.repository.BidRepository;
import com.bidglass.repository.NotificationRepository;
import com.bidglass.repository.UserRepository;
import com.bidglass.security.JwtService;
import com.bidglass.service.ClosingService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase2Wave0AcceptanceTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired AuctionRepository auctions;
    @Autowired BidRepository bids;
    @Autowired NotificationRepository notifications;
    @Autowired AutoBidRepository autoBids;
    @Autowired JwtService jwt;
    @Autowired ClosingService closing;

    private User user(String name, Role role) {
        String id = Long.toUnsignedString(System.nanoTime());
        return users.save(new User(name, id + "@phase2.test", "hash", role));
    }

    private Cookie cookie(User user) { return new Cookie("bg_session", jwt.generateToken(user)); }

    private EnglishAuction auction(User owner, String title, AuctionStatus status) {
        EnglishAuction a = new EnglishAuction();
        a.setTitle(title); a.setDescription("Wave 0 test fixture"); a.setCategory("Test");
        a.setStartPrice(new BigDecimal("100.00")); a.setCurrentPrice(new BigDecimal("100.00"));
        a.setMinIncrement(new BigDecimal("5.00")); a.setStartTime(Instant.now().minus(1, ChronoUnit.HOURS));
        a.setEndTime(Instant.now().plus(1, ChronoUnit.HOURS)); a.setStatus(status); a.setCreatedById(owner.getId());
        return auctions.save(a);
    }

    @Test
    void publicDetailMasksWinnerAndContainsNoEmailField() throws Exception {
        User owner = user("Owner", Role.ADMIN);
        User winner = user("Riya Patel", Role.USER);
        EnglishAuction a = auction(owner, "Public detail privacy", AuctionStatus.ENDED);
        a.setWinnerId(winner.getId());
        a.setCurrentPrice(new BigDecimal("120.00"));
        auctions.save(a);

        mvc.perform(get("/api/auctions/" + a.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.winnerName").value("Riya P."))
                .andExpect(jsonPath("$.data.email").doesNotExist());
    }

    @Test
    void deleteWithBidsUsesConflictStatus() throws Exception {
        User admin = user("Admin", Role.ADMIN);
        User bidder = user("Bidder", Role.USER);
        EnglishAuction a = auction(admin, "Cannot delete after bids", AuctionStatus.ENDED);
        bids.save(new Bid(a.getId(), bidder.getId(), new BigDecimal("100.00")));

        mvc.perform(delete("/api/admin/auctions/" + a.getId()).cookie(cookie(admin)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    void healthIsAvailableWithoutAuthentication() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void generatedOpenApiListsAuctionAndAdminImportRoutes() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("BidGlass Auction API"))
                .andExpect(jsonPath("$.paths['/api/auctions']").exists())
                .andExpect(jsonPath("$.paths['/api/admin/auctions/import']").exists());
    }

    @Test
    void notificationReadAndReadAllUpdateOnlyTheAuthenticatedUser() throws Exception {
        User admin = user("Admin", Role.ADMIN);
        User target = user("Notice Target", Role.USER);
        User other = user("Other Target", Role.USER);
        Notification first = notifications.save(new Notification(target.getId(), NotificationType.OUTBID, "Outbid notice", null));
        Notification second = notifications.save(new Notification(target.getId(), NotificationType.WON, "Won notice", null));
        Notification otherNotice = notifications.save(new Notification(other.getId(), NotificationType.LOST, "Other notice", null));

        mvc.perform(post("/api/me/notifications/" + first.getId() + "/read").cookie(cookie(target)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/me/notifications/read-all").cookie(cookie(target)))
                .andExpect(status().isOk());
        assertTrue(notifications.findById(first.getId()).orElseThrow().isRead());
        assertTrue(notifications.findById(second.getId()).orElseThrow().isRead());
        assertFalse(notifications.findById(otherNotice.getId()).orElseThrow().isRead());
    }

    @Test
    void autoBidCanBeCancelled() throws Exception {
        User owner = user("Owner", Role.ADMIN);
        User bidder = user("Auto Bidder", Role.USER);
        EnglishAuction a = auction(owner, "Auto bid cancel", AuctionStatus.LIVE);
        Cookie cookie = cookie(bidder);

        mvc.perform(put("/api/me/auctions/" + a.getId() + "/autobid").cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"maxAmount\":250}"))
                .andExpect(status().isOk());
        assertTrue(autoBids.findByAuctionIdAndUserId(a.getId(), bidder.getId()).isPresent());

        mvc.perform(delete("/api/me/auctions/" + a.getId() + "/autobid").cookie(cookie))
                .andExpect(status().isOk());
        assertTrue(autoBids.findByAuctionIdAndUserId(a.getId(), bidder.getId()).isEmpty());
    }

    @Test
    void auctionEditPersistsTitleChange() throws Exception {
        User admin = user("Admin", Role.ADMIN);
        EnglishAuction a = auction(admin, "Before edit", AuctionStatus.LIVE);
        String json = "{\"title\":\"After edit\",\"description\":\"Updated\",\"category\":\"Test\"}";

        mvc.perform(put("/api/admin/auctions/" + a.getId()).cookie(cookie(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("After edit"));
    }

    @Test
    void endingAuctionCreatesLostNoticeForLosingBidder() {
        User owner = user("Owner", Role.ADMIN);
        User winner = user("Winner", Role.USER);
        User loser = user("Loser", Role.USER);
        EnglishAuction a = auction(owner, "Loser notice", AuctionStatus.LIVE);
        bids.save(new Bid(a.getId(), loser.getId(), new BigDecimal("105.00")));
        bids.save(new Bid(a.getId(), winner.getId(), new BigDecimal("110.00")));
        a.setCurrentPrice(new BigDecimal("110.00")); a.setHighestBidderId(winner.getId());
        auctions.save(a);

        closing.closeManually(a.getId());
        assertTrue(notifications.findByUserIdOrderByCreatedAtDesc(loser.getId(), PageRequest.of(0, 20)).getContent().stream()
                .anyMatch(n -> n.getType() == NotificationType.LOST && a.getId().equals(n.getAuctionId())));
    }

    @Test
    void bidListReturnsLowestAndHighestVisibleAmounts() throws Exception {
        User owner = user("Owner", Role.ADMIN);
        User bidder = user("Bidder", Role.USER);
        EnglishAuction a = auction(owner, "Bid range", AuctionStatus.LIVE);
        a.setCurrentPrice(new BigDecimal("125.00"));
        a.setHighestBidderId(bidder.getId());
        auctions.save(a);
        bids.save(new Bid(a.getId(), bidder.getId(), new BigDecimal("105.00")));
        bids.save(new Bid(a.getId(), bidder.getId(), new BigDecimal("125.00")));

        mvc.perform(get("/api/auctions/" + a.getId() + "/bids"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lowestAmount").value(105.0))
                .andExpect(jsonPath("$.data.highestAmount").value(125.0));
    }

    @Test
    void trendingRouteReturnsLiveAuctionsInContractShape() throws Exception {
        User owner = user("Owner", Role.ADMIN);
        auction(owner, "Trending live lot", AuctionStatus.LIVE);
        mvc.perform(get("/api/auctions/trending?limit=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].title", hasItem("Trending live lot")));
    }
}
