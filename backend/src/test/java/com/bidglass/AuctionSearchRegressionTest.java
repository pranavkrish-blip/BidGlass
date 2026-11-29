package com.bidglass;

import com.bidglass.domain.EnglishAuction;
import com.bidglass.domain.User;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.Role;
import com.bidglass.repository.AuctionRepository;
import com.bidglass.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Regression coverage for optional, case-insensitive text search using typed JPA predicates. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:auctionsearchregression;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuctionSearchRegressionTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired AuctionRepository auctions;

    @Test
    void auctionListingSearchCategoryAndDetailsUseOptionalTypedPredicates() throws Exception {
        User owner = users.save(new User("Search Fixture", "search-fixture@test.local", "hash", Role.ADMIN));
        EnglishAuction camera = saveAuction(owner, "Vintage Camera", "Collectibles");
        saveAuction(owner, "Vintage Watch", "Fashion");

        mvc.perform(get("/api/auctions").param("q", "CAMERA").param("category", "collectibles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].title").value("Vintage Camera"));

        mvc.perform(get("/api/auctions").param("q", "vintage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].title", hasItem("Vintage Camera")))
                .andExpect(jsonPath("$.data.content[*].title", hasItem("Vintage Watch")));

        mvc.perform(get("/api/auctions").param("category", "FASHION"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].title").value("Vintage Watch"));

        mvc.perform(get("/api/auctions").param("status", "LIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].title", hasItem("Vintage Camera")));

        EnglishAuction hiddenEnded = saveAuction(owner, "Hidden ended lot", "Collectibles");
        hiddenEnded.setStatus(AuctionStatus.ENDED);
        hiddenEnded.setHiddenFromPublic(true);
        auctions.save(hiddenEnded);

        mvc.perform(get("/api/auctions").param("status", "ALL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].title", org.hamcrest.Matchers.not(hasItem("Hidden ended lot"))));

        mvc.perform(get("/api/auctions").param("status", "ALL").param("includeHidden", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].title").value(org.hamcrest.Matchers.not(hasItem("Hidden ended lot"))));

        mvc.perform(get("/api/auctions/{id}", camera.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Vintage Camera"));
    }

    private EnglishAuction saveAuction(User owner, String title, String category) {
        EnglishAuction auction = new EnglishAuction();
        auction.setTitle(title);
        auction.setDescription("Search regression fixture");
        auction.setCategory(category);
        auction.setStartPrice(new BigDecimal("100.00"));
        auction.setCurrentPrice(new BigDecimal("100.00"));
        auction.setMinIncrement(new BigDecimal("5.00"));
        auction.setStartTime(Instant.now().minusSeconds(60));
        auction.setEndTime(Instant.now().plusSeconds(3600));
        auction.setStatus(AuctionStatus.LIVE);
        auction.setCreatedById(owner.getId());
        return auctions.save(auction);
    }
}
