package com.bidglass;

import com.bidglass.domain.EnglishAuction;
import com.bidglass.domain.User;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.Role;
import com.bidglass.repository.AuctionRepository;
import com.bidglass.repository.UserRepository;
import com.bidglass.security.JwtService;
import com.bidglass.service.ClosingService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LabAndAdminControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private ClosingService closingService;

    private Cookie cookieFor(User u) {
        return new Cookie("bg_session", jwtService.generateToken(u));
    }

    @Test
    void adminCannotBidAndAntiSnipeExtendsAuction() throws Exception {
        User admin = userRepository.save(new User("Admin", "adm-" + System.nanoTime() + "@test.local", "hash", Role.ADMIN));
        User bidder = userRepository.save(new User("User", "usr-" + System.nanoTime() + "@test.local", "hash", Role.USER));

        EnglishAuction a = new EnglishAuction();
        a.setTitle("Anti-Snipe Watch");
        a.setDescription("Ending in 20 seconds");
        a.setCategory("Collectibles");
        a.setStartPrice(new BigDecimal("1000.00"));
        a.setCurrentPrice(new BigDecimal("1000.00"));
        a.setMinIncrement(new BigDecimal("50.00"));
        a.setStartTime(Instant.now().minus(5, ChronoUnit.MINUTES));
        Instant originalEnd = Instant.now().plusSeconds(25);
        a.setEndTime(originalEnd);
        a.setStatus(AuctionStatus.LIVE);
        a.setCreatedById(admin.getId());
        a = (EnglishAuction) auctionRepository.save(a);

        // Logged-out cannot bid -> 401
        mockMvc.perform(post("/api/auctions/" + a.getId() + "/bids")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("amount", 1000))))
                .andExpect(status().isUnauthorized());

        // Admin cannot bid -> 403
        mockMvc.perform(post("/api/auctions/" + a.getId() + "/bids")
                        .cookie(cookieFor(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("amount", 1000))))
                .andExpect(status().isForbidden());

        // User bid within last 60s succeeds and extends endTime by 2 minutes
        mockMvc.perform(post("/api/auctions/" + a.getId() + "/bids")
                        .cookie(cookieFor(bidder))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("amount", 1000))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));

        EnglishAuction extended = (EnglishAuction) auctionRepository.findById(a.getId()).orElseThrow();
        assertTrue(extended.getEndTime().isAfter(originalEnd.plusSeconds(60)), "Anti-snipe must extend end time by 2 min");

        // Manual close picks bidder as winner
        closingService.closeManually(a.getId());
        EnglishAuction closed = (EnglishAuction) auctionRepository.findById(a.getId()).orElseThrow();
        assertEquals(AuctionStatus.ENDED, closed.getStatus());
        assertEquals(bidder.getId(), closed.getWinnerId());
    }

    @Test
    void adminLabAndDiagnosticsEndpointsReturnStructuredResults() throws Exception {
        User admin = userRepository.save(new User("Lab Admin", "lab-" + System.nanoTime() + "@test.local", "hash", Role.ADMIN));
        Cookie adminCookie = cookieFor(admin);

        mockMvc.perform(get("/api/admin/diagnostics").cookie(adminCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.heapMaxMb").exists())
                .andExpect(jsonPath("$.data.collectors").isArray());

        mockMvc.perform(post("/api/admin/lab/collections?n=10000").cookie(adminCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.experiment").value("collections"))
                .andExpect(jsonPath("$.data.rows").isArray());

        mockMvc.perform(post("/api/admin/lab/strings?n=1000").cookie(adminCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.experiment").value("strings"));

        mockMvc.perform(post("/api/admin/lab/memory?n=10000").cookie(adminCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.experiment").value("memory"));

        mockMvc.perform(post("/api/admin/lab/race?threads=4&increments=1000").cookie(adminCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.experiment").value("race"));
    }
}
