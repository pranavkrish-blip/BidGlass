package com.bidglass;

import com.bidglass.domain.EnglishAuction;
import com.bidglass.domain.Notification;
import com.bidglass.domain.User;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.NotificationType;
import com.bidglass.domain.enums.Role;
import com.bidglass.repository.AuctionRepository;
import com.bidglass.repository.NotificationRepository;
import com.bidglass.repository.UserRepository;
import com.bidglass.security.JwtService;
import com.bidglass.service.ClosingService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EnhancementFeaturesTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private ClosingService closingService;

    @Autowired
    private JwtService jwtService;

    private Cookie cookieFor(User u) {
        return new Cookie("bg_session", jwtService.generateToken(u));
    }

    @Test
    void watchlistEndingSoonReminderAndRelatedEndpointsWork() throws Exception {
        User admin = userRepository.save(new User("Admin", "ef-adm-" + System.nanoTime() + "@test.local", "hash", Role.ADMIN));
        User watcher = userRepository.save(new User("Watcher", "ef-usr-" + System.nanoTime() + "@test.local", "hash", Role.USER));

        EnglishAuction endingSoon = new EnglishAuction();
        endingSoon.setTitle("Ending Soon Watch Item");
        endingSoon.setDescription("Ends within 4 minutes");
        endingSoon.setCategory("Art");
        endingSoon.setStartPrice(new BigDecimal("2000.00"));
        endingSoon.setCurrentPrice(new BigDecimal("2000.00"));
        endingSoon.setMinIncrement(new BigDecimal("100.00"));
        endingSoon.setStartTime(Instant.now().minus(10, ChronoUnit.MINUTES));
        endingSoon.setEndTime(Instant.now().plus(4, ChronoUnit.MINUTES));
        endingSoon.setStatus(AuctionStatus.LIVE);
        endingSoon.setCreatedById(admin.getId());
        endingSoon = (EnglishAuction) auctionRepository.save(endingSoon);

        EnglishAuction sibling = new EnglishAuction();
        sibling.setTitle("Sibling Art Item");
        sibling.setDescription("Same category live item");
        sibling.setCategory("Art");
        sibling.setStartPrice(new BigDecimal("1500.00"));
        sibling.setCurrentPrice(new BigDecimal("1500.00"));
        sibling.setMinIncrement(new BigDecimal("100.00"));
        sibling.setStartTime(Instant.now().minus(10, ChronoUnit.MINUTES));
        sibling.setEndTime(Instant.now().plus(60, ChronoUnit.MINUTES));
        sibling.setStatus(AuctionStatus.LIVE);
        sibling.setCreatedById(admin.getId());
        sibling = (EnglishAuction) auctionRepository.save(sibling);

        Cookie userCookie = cookieFor(watcher);
        mockMvc.perform(post("/api/me/watchlist/" + endingSoon.getId()).cookie(userCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.watching").value(true));

        mockMvc.perform(get("/api/me/watchlist").cookie(userCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].auction.id").value(endingSoon.getId()));

        mockMvc.perform(get("/api/auctions/" + endingSoon.getId() + "/related"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(sibling.getId()));

        // Scheduler cycle triggers 5-min ENDING_SOON notification once
        closingService.processDueAuctions();
        closingService.processDueAuctions();
        final Long endingSoonId = endingSoon.getId();
        List<Notification> notices = notificationRepository.findByUserIdOrderByCreatedAtDesc(watcher.getId(), PageRequest.of(0, 10)).getContent();
        long endingAlerts = notices.stream().filter(n -> n.getType() == NotificationType.ENDING_SOON && endingSoonId.equals(n.getAuctionId())).count();
        assertEquals(1, endingAlerts, "Watcher should receive exactly one ENDING_SOON notification");
    }

    @Test
    void leaderboardExcludesBotsAndDemoToggleStopsCleanly() throws Exception {
        User admin = userRepository.save(new User("Admin", "lb-adm-" + System.nanoTime() + "@test.local", "hash", Role.ADMIN));
        User human = userRepository.save(new User("Riya Patel", "lb-hum-" + System.nanoTime() + "@test.local", "hash", Role.USER));
        User bot = new User("Bot Bidder", "lb-bot-" + System.nanoTime() + "@demo.bidglass", "hash", Role.USER);
        bot.setBot(true);
        bot = userRepository.save(bot);

        EnglishAuction humanWin = new EnglishAuction();
        humanWin.setTitle("Human Won Lot");
        humanWin.setDescription("Won by real user");
        humanWin.setCategory("Home");
        humanWin.setStartPrice(new BigDecimal("1000.00"));
        humanWin.setCurrentPrice(new BigDecimal("2500.00"));
        humanWin.setMinIncrement(new BigDecimal("100.00"));
        humanWin.setStartTime(Instant.now().minus(60, ChronoUnit.MINUTES));
        humanWin.setEndTime(Instant.now().minus(5, ChronoUnit.MINUTES));
        humanWin.setStatus(AuctionStatus.ENDED);
        humanWin.setWinnerId(human.getId());
        humanWin.setCreatedById(admin.getId());
        auctionRepository.save(humanWin);

        EnglishAuction botWin = new EnglishAuction();
        botWin.setTitle("Bot Won Lot");
        botWin.setDescription("Won by bot");
        botWin.setCategory("Home");
        botWin.setStartPrice(new BigDecimal("1000.00"));
        botWin.setCurrentPrice(new BigDecimal("9900.00"));
        botWin.setMinIncrement(new BigDecimal("100.00"));
        botWin.setStartTime(Instant.now().minus(60, ChronoUnit.MINUTES));
        botWin.setEndTime(Instant.now().minus(5, ChronoUnit.MINUTES));
        botWin.setStatus(AuctionStatus.ENDED);
        botWin.setWinnerId(bot.getId());
        botWin.setCreatedById(admin.getId());
        auctionRepository.save(botWin);

        mockMvc.perform(get("/api/leaderboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].name", hasItem("Riya P.")))
                .andExpect(jsonPath("$.data[*].name", not(hasItem("Bot B."))));

        Cookie adminCookie = cookieFor(admin);
        mockMvc.perform(post("/api/admin/demo/start").cookie(adminCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.running").value(true));

        mockMvc.perform(post("/api/admin/demo/stop").cookie(adminCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.running").value(false));

        mockMvc.perform(put("/api/me/auctions/" + humanWin.getId() + "/autobid")
                        .cookie(cookieFor(human))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("maxAmount", 3000))))
                .andExpect(status().isConflict());
    }
}
