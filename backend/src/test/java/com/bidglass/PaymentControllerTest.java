package com.bidglass;

import com.bidglass.domain.EnglishAuction;
import com.bidglass.domain.PaymentSession;
import com.bidglass.domain.User;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.PaymentStatus;
import com.bidglass.domain.enums.Role;
import com.bidglass.repository.AuctionRepository;
import com.bidglass.repository.PaymentSessionRepository;
import com.bidglass.repository.UserRepository;
import com.bidglass.security.JwtService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaymentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private PaymentSessionRepository paymentSessionRepository;

    @Autowired
    private JwtService jwtService;

    private Cookie cookieFor(User u) {
        return new Cookie("bg_session", jwtService.generateToken(u));
    }

    private EnglishAuction createClosedAuction(User admin, User winner) {
        EnglishAuction auction = new EnglishAuction();
        auction.setTitle("Won Item " + System.nanoTime());
        auction.setDescription("Closed auction ready for payment");
        auction.setCategory("Gadgets");
        auction.setStartPrice(new BigDecimal("5000.00"));
        auction.setCurrentPrice(new BigDecimal("7500.00"));
        auction.setMinIncrement(new BigDecimal("500.00"));
        auction.setStartTime(Instant.now().minus(2, ChronoUnit.HOURS));
        auction.setEndTime(Instant.now().minus(5, ChronoUnit.MINUTES));
        auction.setStatus(AuctionStatus.ENDED);
        auction.setHighestBidderId(winner.getId());
        auction.setWinnerId(winner.getId());
        auction.setCreatedById(admin.getId());
        return (EnglishAuction) auctionRepository.save(auction);
    }

    @Test
    void paymentFlowEnforcesWinnerOnlyFourMinuteWindowAndNoDuplicates() throws Exception {
        User admin = userRepository.save(new User("Admin", "pay-adm-" + System.nanoTime() + "@test.local", "hash", Role.ADMIN));
        User winner = userRepository.save(new User("Winner", "pay-win-" + System.nanoTime() + "@test.local", "hash", Role.USER));
        User other = userRepository.save(new User("Other", "pay-oth-" + System.nanoTime() + "@test.local", "hash", Role.USER));

        EnglishAuction ended = createClosedAuction(admin, winner);

        // Unauthenticated rejected (401)
        mockMvc.perform(post("/api/auctions/{id}/payment/start", ended.getId()))
                .andExpect(status().isUnauthorized());

        // Admin rejected (403)
        mockMvc.perform(post("/api/auctions/{id}/payment/start", ended.getId()).cookie(cookieFor(admin)))
                .andExpect(status().isForbidden());

        // Non-winning bidder rejected (403)
        mockMvc.perform(post("/api/auctions/{id}/payment/start", ended.getId()).cookie(cookieFor(other)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(containsString("winning bidder")));

        // Winner starts payment session -> 4-minute countdown, PENDING, server reference
        mockMvc.perform(post("/api/auctions/{id}/payment/start", ended.getId()).cookie(cookieFor(winner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.amount").value(7500.00))
                .andExpect(jsonPath("$.data.remainingSeconds", allOf(greaterThan(220), lessThanOrEqualTo(240))))
                .andExpect(jsonPath("$.data.reference", startsWith("BG-PAY-" + ended.getId() + "-")));

        PaymentSession first = paymentSessionRepository.findByAuctionId(ended.getId()).orElseThrow();

        // Repeated start is idempotent (same session & deadline)
        mockMvc.perform(post("/api/auctions/{id}/payment/start", ended.getId()).cookie(cookieFor(winner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reference").value(first.getReference()));

        // Non-winner cannot GET or confirm
        mockMvc.perform(get("/api/auctions/{id}/payment", ended.getId()).cookie(cookieFor(other)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/auctions/{id}/payment/confirm", ended.getId()).cookie(cookieFor(other)))
                .andExpect(status().isForbidden());

        // Winner confirms payment
        mockMvc.perform(post("/api/auctions/{id}/payment/confirm", ended.getId()).cookie(cookieFor(winner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.paidAt").isNotEmpty());

        // Duplicate confirmation rejected with 409
        mockMvc.perform(post("/api/auctions/{id}/payment/confirm", ended.getId()).cookie(cookieFor(winner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("already been confirmed")));
    }

    @Test
    void expiredSessionRejectsConfirmationAndPersistsExpiredStatus() throws Exception {
        User admin = userRepository.save(new User("Admin", "exp-adm-" + System.nanoTime() + "@test.local", "hash", Role.ADMIN));
        User winner = userRepository.save(new User("Winner", "exp-win-" + System.nanoTime() + "@test.local", "hash", Role.USER));

        EnglishAuction ended = createClosedAuction(admin, winner);
        mockMvc.perform(post("/api/auctions/{id}/payment/start", ended.getId()).cookie(cookieFor(winner)))
                .andExpect(status().isOk());

        PaymentSession session = paymentSessionRepository.findByAuctionId(ended.getId()).orElseThrow();
        session.setDeadline(Instant.now().minusSeconds(5));
        paymentSessionRepository.save(session);

        mockMvc.perform(post("/api/auctions/{id}/payment/confirm", ended.getId()).cookie(cookieFor(winner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("expired")));

        PaymentSession updated = paymentSessionRepository.findByAuctionId(ended.getId()).orElseThrow();
        assertEquals(PaymentStatus.EXPIRED, updated.getStatus());
    }

    @Test
    void liveAuctionCannotStartPayment() throws Exception {
        User admin = userRepository.save(new User("Admin", "live-adm-" + System.nanoTime() + "@test.local", "hash", Role.ADMIN));
        User bidder = userRepository.save(new User("Bidder", "live-bid-" + System.nanoTime() + "@test.local", "hash", Role.USER));

        EnglishAuction live = new EnglishAuction();
        live.setTitle("Still Live " + System.nanoTime());
        live.setDescription("Live auction");
        live.setCategory("Gadgets");
        live.setStartPrice(new BigDecimal("1000.00"));
        live.setCurrentPrice(new BigDecimal("1000.00"));
        live.setMinIncrement(new BigDecimal("100.00"));
        live.setStartTime(Instant.now().minus(10, ChronoUnit.MINUTES));
        live.setEndTime(Instant.now().plus(24, ChronoUnit.HOURS));
        live.setStatus(AuctionStatus.LIVE);
        live.setCreatedById(admin.getId());
        live = (EnglishAuction) auctionRepository.save(live);

        mockMvc.perform(post("/api/auctions/{id}/payment/start", live.getId()).cookie(cookieFor(bidder)))
                .andExpect(status().isConflict());
    }
}
