package com.bidglass;

import com.bidglass.domain.Bid;
import com.bidglass.domain.EnglishAuction;
import com.bidglass.domain.User;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.Role;
import com.bidglass.repository.AuctionRepository;
import com.bidglass.service.EventPublisher;
import com.bidglass.repository.BidRepository;
import com.bidglass.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:auctionvisibility;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuctionVisibilityIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired AuctionRepository auctions;
    @Autowired BidRepository bids;
    @Autowired EventPublisher eventPublisher;

    @Test
    void hideRestorePreservesPublicAndAdminAuctionAndBidAccess() throws Exception {
        String suffix = UUID.randomUUID().toString();
        User admin = users.save(new User("Visibility Admin", "vis-admin-" + suffix + "@test.local", "hash", Role.ADMIN));
        User bidder = users.save(new User("Visibility Bidder", "vis-bidder-" + suffix + "@test.local", "hash", Role.USER));
        EnglishAuction ended = saveAuction(admin, "Visibility lot " + suffix, AuctionStatus.ENDED);
        org.junit.jupiter.api.Assertions.assertFalse(ended.isHiddenFromPublic());
        Bid existingBid = bids.save(new Bid(ended.getId(), bidder.getId(), new BigDecimal("125.00")));
        eventPublisher.publishClosed(ended.getId(), bidder.getId(), existingBid.getAmount());

        setHidden(admin, ended, true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hiddenFromPublic").value(true));

        mvc.perform(get("/api/auctions").param("status", "ALL").param("q", "Visibility lot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].title", not(hasItem(ended.getTitle()))));
        mvc.perform(get("/api/auctions").param("status", "ALL").param("category", "Collectibles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].title", not(hasItem(ended.getTitle()))));
        mvc.perform(get("/api/auctions/{id}", ended.getId())).andExpect(status().isNotFound());
        mvc.perform(get("/api/auctions/{id}", ended.getId()).with(as(bidder))).andExpect(status().isNotFound());
        mvc.perform(get("/api/auctions/{id}/bids", ended.getId())).andExpect(status().isNotFound());
        mvc.perform(get("/api/auctions/{id}/bids", ended.getId()).with(as(bidder))).andExpect(status().isNotFound());
        mvc.perform(get("/api/auctions/{id}/related", ended.getId())).andExpect(status().isNotFound());
        mvc.perform(get("/api/auctions/{id}/stream", ended.getId())).andExpect(status().isNotFound());
        mvc.perform(get("/api/activity/recent"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].auctionId", not(hasItem(ended.getId().intValue()))));

        mvc.perform(get("/api/auctions").param("status", "ALL").param("includeHidden", "true").with(as(bidder)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].title", not(hasItem(ended.getTitle()))));
        mvc.perform(get("/api/auctions").param("status", "ALL").param("includeHidden", "true").with(as(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].title", hasItem(ended.getTitle())));
        mvc.perform(get("/api/auctions/{id}", ended.getId()).with(as(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value(ended.getTitle()));
        mvc.perform(get("/api/auctions/{id}/bids", ended.getId()).with(as(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.count").value(1))
                .andExpect(jsonPath("$.data.bids[0].id").value(existingBid.getId()));

        setHidden(admin, ended, false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hiddenFromPublic").value(false));
        mvc.perform(get("/api/auctions").param("status", "ALL").param("q", "Visibility lot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].title", hasItem(ended.getTitle())));
        mvc.perform(get("/api/auctions/{id}", ended.getId())).andExpect(status().isOk());
        mvc.perform(get("/api/auctions/{id}/bids", ended.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.count").value(1))
                .andExpect(jsonPath("$.data.bids[0].id").value(existingBid.getId()));
    }

    @Test
    void onlyAdminsCanChangeVisibilityAndOnlyEndedAuctionsCanBeChanged() throws Exception {
        String suffix = UUID.randomUUID().toString();
        User admin = users.save(new User("Visibility Admin", "vis-admin-" + suffix + "@test.local", "hash", Role.ADMIN));
        User user = users.save(new User("Visibility User", "vis-user-" + suffix + "@test.local", "hash", Role.USER));
        EnglishAuction live = saveAuction(admin, "Live lot " + suffix, AuctionStatus.LIVE);
        EnglishAuction scheduled = saveAuction(admin, "Scheduled lot " + suffix, AuctionStatus.SCHEDULED);

        for (EnglishAuction auction : List.of(live, scheduled)) {
            setHidden(admin, auction, true).andExpect(status().isConflict());
            setHidden(admin, auction, false).andExpect(status().isConflict());
        }

        EnglishAuction ended = saveAuction(admin, "Unauthorized lot " + suffix, AuctionStatus.ENDED);
        mvc.perform(post("/api/admin/auctions/{id}/visibility", ended.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hiddenFromPublic\":true}")
                        .with(as(user)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/auctions/{id}/visibility", ended.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hiddenFromPublic\":true}"))
                .andExpect(status().isUnauthorized());
        org.junit.jupiter.api.Assertions.assertFalse(auctions.findById(ended.getId()).orElseThrow().isHiddenFromPublic());
    }

    private org.springframework.test.web.servlet.ResultActions setHidden(User admin, EnglishAuction auction, boolean hidden) throws Exception {
        return mvc.perform(post("/api/admin/auctions/{id}/visibility", auction.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"hiddenFromPublic\":" + hidden + "}")
                .with(as(admin)));
    }

    private RequestPostProcessor as(User user) {
        return authentication(new UsernamePasswordAuthenticationToken(
                user, null, List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))));
    }

    private EnglishAuction saveAuction(User owner, String title, AuctionStatus status) {
        EnglishAuction auction = new EnglishAuction();
        auction.setTitle(title);
        auction.setDescription("Visibility test fixture");
        auction.setCategory("Collectibles");
        auction.setStartPrice(new BigDecimal("100.00"));
        auction.setCurrentPrice(new BigDecimal("125.00"));
        auction.setMinIncrement(new BigDecimal("5.00"));
        Instant now = Instant.now();
        auction.setStartTime(status == AuctionStatus.SCHEDULED ? now.plusSeconds(3600) : now.minusSeconds(3600));
        auction.setEndTime(status == AuctionStatus.LIVE ? now.plusSeconds(3600) : now.minusSeconds(60));
        auction.setStatus(status);
        auction.setCreatedById(owner.getId());
        return auctions.save(auction);
    }
}
