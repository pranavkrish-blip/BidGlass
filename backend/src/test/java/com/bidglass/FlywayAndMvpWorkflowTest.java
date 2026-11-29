package com.bidglass;

import com.bidglass.domain.Auction;
import com.bidglass.domain.PaymentSession;
import com.bidglass.domain.User;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.PaymentStatus;
import com.bidglass.domain.enums.Role;
import com.bidglass.repository.AuctionRepository;
import com.bidglass.repository.BidRepository;
import com.bidglass.repository.PaymentSessionRepository;
import com.bidglass.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies Flyway migrations (V1 + V2), Hibernate schema validation, 30-day seeded demo auctions,
 * five demo account logins, and the complete search -> multi-bidder -> admin close -> payment flow
 * on an isolated in-memory H2 database.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:flyway_mvp_verify;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true",
        "app.jwt.secret=test-only-secret-key-at-least-32-bytes-long",
        "app.admin.emails=admin@bidglass.local",
        "app.demo-mode=true"
})
class FlywayAndMvpWorkflowTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private BidRepository bidRepository;

    @Autowired
    private PaymentSessionRepository paymentSessionRepository;

    private Cookie loginAs(String email, String password, Role expectedRole) throws Exception {
        var res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value(expectedRole.name()))
                .andReturn();
        Cookie cookie = res.getResponse().getCookie("bg_session");
        assertNotNull(cookie);
        return cookie;
    }

    @Test
    void freshFlywayDbSeedsFiveDemoAccountsTwelveThirtyDayAuctionsAndCompletesFullWorkflow() throws Exception {
        // 1. Verify all 5 demo accounts log in with BCrypt password verification and expected roles
        Cookie adminCookie = loginAs("admin@bidglass.local", "Admin@12345", Role.ADMIN);
        Cookie b1Cookie = loginAs("bidder1@bidglass.local", "Bidder1Pass!", Role.USER);
        Cookie b2Cookie = loginAs("bidder2@bidglass.local", "Bidder2Pass!", Role.USER);
        Cookie b3Cookie = loginAs("bidder3@bidglass.local", "Bidder3Pass!", Role.USER);
        Cookie b4Cookie = loginAs("bidder4@bidglass.local", "Bidder4Pass!", Role.USER);
        assertNotNull(b4Cookie);

        // 2. Verify 12 demo auctions cover all 7 categories, 30-day duration, and local image files exist
        List<Auction> seeded = auctionRepository.findAll();
        assertEquals(12, seeded.size());

        Set<String> categories = seeded.stream().map(Auction::getCategory).collect(Collectors.toSet());
        assertEquals(
                Set.of("Electronics", "Gadgets", "Collectibles", "Art", "Books", "Fashion", "Home"),
                categories
        );

        for (Auction a : seeded) {
            assertEquals(AuctionStatus.LIVE, a.getStatus());
            long days = Duration.between(a.getStartTime(), a.getEndTime()).toDays();
            assertEquals(30L, days, "Auction '" + a.getTitle() + "' must have 30-day duration");
            assertNotNull(a.getImageUrl());
            assertTrue(a.getImageUrl().startsWith("/auction-images/"));
            Path imgPath = Path.of("..", "frontend", "public", a.getImageUrl().substring(1));
            assertTrue(Files.exists(imgPath), "Missing image file: " + imgPath);
        }

        // 3. Search for an auction by keyword and category
        mockMvc.perform(get("/api/auctions")
                        .param("q", "iPhone")
                        .param("category", "Electronics")
                        .param("status", "LIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.content[0].title", containsString("iPhone 15 Pro Max")));

        Auction target = seeded.stream()
                .filter(a -> a.getTitle().contains("iPhone 15 Pro Max"))
                .findFirst()
                .orElseThrow();

        // 4. Multi-account bidding: Bidder 1 bids 85000, Bidder 2 outbids at 86000, Bidder 3 low bid rejected
        mockMvc.perform(post("/api/auctions/{id}/bids", target.getId())
                        .cookie(b1Cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 85000.00}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/auctions/{id}/bids", target.getId())
                        .cookie(b2Cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 86000.00}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/auctions/{id}/bids", target.getId())
                        .cookie(b3Cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 85500.00}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("86500")));

        // 5. Verify bid history persistence
        mockMvc.perform(get("/api/auctions/{id}/bids", target.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.count").value(2))
                .andExpect(jsonPath("$.data.bids[0].bidderName").value("Bidder Two"))
                .andExpect(jsonPath("$.data.bids[1].bidderName").value("Bidder One"));
        assertEquals(2L, bidRepository.countByAuctionId(target.getId()));

        User bidder2 = userRepository.findByEmail("bidder2@bidglass.local").orElseThrow();

        // 6. Admin closes auction early -> Bidder Two becomes winner
        mockMvc.perform(post("/api/admin/auctions/{id}/close", target.getId())
                        .cookie(adminCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ENDED"))
                .andExpect(jsonPath("$.data.winnerId").value(bidder2.getId()));

        mockMvc.perform(get("/api/auctions/{id}", target.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.winnerName").value("Bidder T."));

        // 7. Only winner (Bidder Two) can access payment
        mockMvc.perform(post("/api/auctions/{id}/payment/start", target.getId()).cookie(b1Cookie))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/auctions/{id}/payment/start", target.getId()).cookie(adminCookie))
                .andExpect(status().isForbidden());

        // 8. Winner starts payment -> 4-minute deadline, persistent across repeated /start (refresh)
        var start1 = mockMvc.perform(post("/api/auctions/{id}/payment/start", target.getId()).cookie(b2Cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.remainingSeconds", allOf(greaterThan(220), lessThanOrEqualTo(240))))
                .andReturn();
        String ref1 = objectMapper.readTree(start1.getResponse().getContentAsString()).path("data").path("reference").asText();
        String deadline1 = objectMapper.readTree(start1.getResponse().getContentAsString()).path("data").path("deadline").asText();

        var start2 = mockMvc.perform(post("/api/auctions/{id}/payment/start", target.getId()).cookie(b2Cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reference").value(ref1))
                .andReturn();
        String deadline2 = objectMapper.readTree(start2.getResponse().getContentAsString()).path("data").path("deadline").asText();
        assertEquals(
                Instant.parse(deadline1).truncatedTo(ChronoUnit.MILLIS),
                Instant.parse(deadline2).truncatedTo(ChronoUnit.MILLIS)
        );

        // 9. Winner confirms ("I've Paid") -> persisted PAID, duplicate blocked with 409
        mockMvc.perform(post("/api/auctions/{id}/payment/confirm", target.getId()).cookie(b2Cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"));

        PaymentSession persisted = paymentSessionRepository.findByAuctionId(target.getId()).orElseThrow();
        assertEquals(PaymentStatus.PAID, persisted.getStatus());

        mockMvc.perform(post("/api/auctions/{id}/payment/confirm", target.getId()).cookie(b2Cookie))
                .andExpect(status().isConflict());
    }
}
