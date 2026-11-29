package com.bidglass.config;

import com.bidglass.domain.Auction;
import com.bidglass.domain.Bid;
import com.bidglass.domain.EnglishAuction;
import com.bidglass.domain.SealedBidAuction;
import com.bidglass.domain.User;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.AuctionType;
import com.bidglass.domain.enums.Role;
import com.bidglass.repository.AuctionRepository;
import com.bidglass.repository.BidRepository;
import com.bidglass.repository.UserRepository;
import com.bidglass.service.NotificationService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Seeds initial users and auctions on first startup if the database is empty.
 * Reads reference/seed/users.json and reference/seed/auctions.json if present,
 * falling back to 12 in-code sample auctions.
 */
@Component
@Profile("dev")
public class SeedLoader implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SeedLoader.class);

    private final UserRepository userRepository;
    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;
    private final NotificationService notificationService;

    public SeedLoader(UserRepository userRepository,
                      AuctionRepository auctionRepository,
                      BidRepository bidRepository,
                      PasswordEncoder passwordEncoder,
                      ObjectMapper objectMapper,
                      NotificationService notificationService) {
        this.userRepository = userRepository;
        this.auctionRepository = auctionRepository;
        this.bidRepository = bidRepository;
        this.passwordEncoder = passwordEncoder;
        this.objectMapper = objectMapper;
        this.notificationService = notificationService;
    }

    @Override
    public void run(String... args) {
        User admin = seedUsers();
        seedAuctions(admin.getId());
    }

    private User seedUsers() {
        User admin = userRepository.findByEmail("admin@bidglass.local").orElse(null);

        // Ensure demo users exist (idempotent). This block runs only on first startup when DB is empty.
        if (userRepository.count() == 0) {
            Path usersPath = resolveReferencePath("reference/seed/users.json");
            if (usersPath != null && Files.exists(usersPath)) {
                try {
                    JsonNode root = objectMapper.readTree(Files.readString(usersPath));
                    JsonNode usersNode = root.get("users");
                    if (usersNode != null && usersNode.isArray()) {
                        for (JsonNode u : usersNode) {
                            Role role = Role.valueOf(u.get("role").asText("USER"));
                            User entity = new User(
                                    u.get("name").asText(),
                                    u.get("email").asText().toLowerCase(),
                                    passwordEncoder.encode(u.get("password").asText()),
                                    role
                            );
                            User saved = userRepository.save(entity);
                            if (role == Role.ADMIN) {
                                admin = saved;
                            }
                        }
                        log.info("Seeded {} users from {}", usersNode.size(), usersPath);
                    }
                } catch (Exception ex) {
                    log.warn("Could not read reference/seed/users.json, falling back to default admin: {}", ex.getMessage());
                }
            }

            if (admin == null) {
                admin = userRepository.save(new User("BidGlass Admin", "admin@bidglass.local",
                        passwordEncoder.encode("Admin@12345"), Role.ADMIN));
                userRepository.save(new User("Demo Bidder", "user@bidglass.local",
                        passwordEncoder.encode("User@12345"), Role.USER));
            }
        }

        // Idempotently ensure the 6 fictional bot accounts from ended-history-rules.md exist
        // ---- WP-01: Demo accounts (1 admin + 4 bidders) ----
        // Admin already ensured above (admin@bidglass.local).
        // Create four bidder accounts with known credentials if they do not exist.
        String[][] demoBidders = {
            {"Bidder One", "bidder1@bidglass.local", "Bidder1Pass!"},
            {"Bidder Two", "bidder2@bidglass.local", "Bidder2Pass!"},
            {"Bidder Three", "bidder3@bidglass.local", "Bidder3Pass!"},
            {"Bidder Four", "bidder4@bidglass.local", "Bidder4Pass!"}
        };
        for (String[] d : demoBidders) {
            if (userRepository.findByEmail(d[1]).isEmpty()) {
                User u = new User(d[0], d[1], passwordEncoder.encode(d[2]), Role.USER);
                userRepository.save(u);
                log.info("Created demo bidder {}", d[1]);
            }
        }

        // Existing bot accounts from docs remain unchanged.

        String[][] bots = {
                {"Diya Nair", "diya.nair@demo.bidglass"},
                {"Kabir Verma", "kabir.verma@demo.bidglass"},
                {"Meera Joshi", "meera.joshi@demo.bidglass"},
                {"Siddharth Rao", "siddharth.rao@demo.bidglass"},
                {"Tanya Kapoor", "tanya.kapoor@demo.bidglass"},
                {"Arjun Kulkarni", "arjun.kulkarni@demo.bidglass"}
        };
        for (String[] b : bots) {
            if (userRepository.findByEmail(b[1]).isEmpty()) {
                User bot = new User(b[0], b[1], passwordEncoder.encode("BotOnly@12345"), Role.USER);
                bot.setBot(true);
                userRepository.save(bot);
            }
        }

        return admin != null ? admin : userRepository.findAll().get(0);
    }

    private void seedAuctions(Long adminId) {
        Instant now = Instant.now();
        boolean loaded = seedFile("reference/seed/auctions.json", adminId, now, false);
        loaded |= seedFile("reference/seed/auctions-extra.json", adminId, now, true);
        if (loaded || auctionRepository.count() > 0) return;

        // In-code fallback: 12 sample auctions
        String[] cats = {"Gadgets", "Collectibles", "Art", "Fashion", "Books", "Home"};
        for (int i = 1; i <= 12; i++) {
            boolean sealed = (i % 4 == 0);
            Auction a = sealed ? new SealedBidAuction() : new EnglishAuction();
            a.setTitle("Sample " + cats[(i - 1) % cats.length] + " Lot #" + i);
            a.setDescription("Curated sample item #" + i + " seeded automatically for local testing.");
            a.setCategory(cats[(i - 1) % cats.length]);
            a.setImageUrl("/auction-images/sample-" + i + "-1.jpg");
            BigDecimal price = BigDecimal.valueOf(1000L * i);
            a.setStartPrice(price);
            a.setCurrentPrice(price);
            a.setMinIncrement(BigDecimal.valueOf(100L * ((i % 3) + 1)));
            a.setStartTime(now.minus(30, ChronoUnit.MINUTES));
            a.setEndTime(now.plus(i <= 2 ? 15L * i : 120L * i, ChronoUnit.MINUTES));
            a.setStatus(AuctionStatus.LIVE);
            a.setCreatedById(adminId);
            auctionRepository.save(a);
        }
        log.info("Seeded 12 fallback sample auctions");
    }

    private boolean seedFile(String relative, Long adminId, Instant now, boolean hasLifecycleState) {
        Path seedPath = resolveReferencePath(relative);
        if (seedPath == null || !Files.exists(seedPath)) return false;
        try {
            JsonNode items = objectMapper.readTree(Files.readString(seedPath));
            if (!items.isArray()) return false;
            for (JsonNode item : items) seedAuction(item, adminId, now, hasLifecycleState);
            log.info("Loaded auction seeds from {}", seedPath);
            return true;
        } catch (Exception ex) {
            log.warn("Could not load {}: {}", relative, ex.getMessage());
            return false;
        }
    }

    private void seedAuction(JsonNode item, Long adminId, Instant now, boolean hasLifecycleState) {
        String title = item.path("title").asText();
        String rawImageUrl = item.path("imageUrl").asText("");
        String slug = item.path("slug").asText(slugFromSeed(item));
        String localImage = rawImageUrl.startsWith("/auction-images/")
                ? rawImageUrl
                : "/auction-images/" + slug + "-1.jpg";
        var existing = auctionRepository.findFirstByTitleIgnoreCase(title);
        if (existing.isPresent()) {
            Auction current = existing.get();
            if (current.getImageUrl() == null || current.getImageUrl().contains("picsum.photos")
                    || !localImage.equals(current.getImageUrl())) {
                current.setImageUrl(localImage);
                auctionRepository.save(current);
            }
            return;
        }

        AuctionType type = AuctionType.valueOf(item.path("type").asText("ENGLISH"));
        Auction auction = type == AuctionType.SEALED_BID ? new SealedBidAuction() : new EnglishAuction();
        BigDecimal startPrice = new BigDecimal(item.path("startPrice").asText("1000"));
        auction.setTitle(title);
        auction.setDescription(item.path("description").asText("Curated BidGlass auction item."));
        auction.setCategory(item.path("category").asText("Collectibles"));
        auction.setImageUrl(localImage);
        auction.setStartPrice(startPrice);
        auction.setCurrentPrice(startPrice);
        auction.setMinIncrement(new BigDecimal(item.path("minIncrement").asText("100")));
        auction.setCreatedById(adminId);

        if (hasLifecycleState) {
            JsonNode timing = item.path("timing");
            String state = item.path("state").asText("LIVE");
            if ("ENDED".equals(state)) {
                long endedAgo = timing.path("endedMinutesAgo").asLong(60);
                int bidCount = timing.path("bidCount").asInt(0);
                auction.setEndTime(now.minus(endedAgo, ChronoUnit.MINUTES));
                auction.setStartTime(auction.getEndTime().minus(Math.max(30, bidCount * 20L), ChronoUnit.MINUTES));
                auction.setStatus(AuctionStatus.ENDED);
                auctionRepository.save(auction);
                seedHistoricalBids(auction, bidCount, "SOLD".equals(timing.path("outcome").asText()), now);
                return;
            }
            if ("SCHEDULED".equals(state)) {
                long startsIn = timing.path("startsInMinutes").asLong(60);
                long durationHours = timing.path("durationHours").asLong(30L * 24L);
                auction.setStartTime(now.plus(startsIn, ChronoUnit.MINUTES));
                auction.setEndTime(auction.getStartTime().plus(durationHours, ChronoUnit.HOURS));
                auction.setStatus(AuctionStatus.SCHEDULED);
            } else {
                long endsIn = timing.path("endsInMinutes").asLong(30L * 24L * 60L);
                auction.setStartTime(now.minus(30, ChronoUnit.MINUTES));
                auction.setEndTime(auction.getStartTime().plus(endsIn, ChronoUnit.MINUTES));
                auction.setStatus(AuctionStatus.LIVE);
            }
        } else {
            long startsIn = item.path("startsInMinutes").asLong(0);
            Instant startTime = now.plus(startsIn, ChronoUnit.MINUTES);
            auction.setStartTime(startTime);
            if (item.has("durationDays")) {
                long durationDays = item.path("durationDays").asLong(30);
                auction.setEndTime(startTime.plus(durationDays, ChronoUnit.DAYS));
            } else {
                long endsIn = item.path("endsInMinutes").asLong(30L * 24L * 60L);
                auction.setEndTime(startTime.plus(endsIn, ChronoUnit.MINUTES));
            }
            auction.setStatus(startsIn > 0 ? AuctionStatus.SCHEDULED : AuctionStatus.LIVE);
        }
        auctionRepository.save(auction);
    }

    private String slugFromSeed(JsonNode item) {
        String imageUrl = item.path("imageUrl").asText();
        if (imageUrl.contains("/seed/")) {
            return imageUrl.substring(imageUrl.indexOf("/seed/") + 6).split("/")[0];
        }
        return item.path("title").asText("auction").toLowerCase()
                .replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    }

    private void seedHistoricalBids(Auction auction, int bidCount, boolean sold, Instant now) {
        if (!sold || bidCount <= 0) return;
        List<User> bidders = userRepository.findAll().stream()
                .filter(user -> user.getRole() == Role.USER)
                .toList();
        if (bidders.isEmpty()) return;

        List<Bid> savedBids = new ArrayList<>();
        BigDecimal amount = auction.getStartPrice();
        for (int i = 0; i < bidCount; i++) {
            User bidder = bidders.get(i % bidders.size());
            if (i > 0) {
                amount = amount.add(auction.getMinIncrement().multiply(BigDecimal.valueOf(1 + (i % 3))));
            }
            Bid bid = new Bid(auction.getId(), bidder.getId(), amount);
            bid.setPlacedAt(auction.getEndTime().minus(3L + (bidCount - 1L - i) * 15L, ChronoUnit.MINUTES));
            savedBids.add(bidRepository.save(bid));
        }

        Bid finalBid = savedBids.get(savedBids.size() - 1);
        auction.setCurrentPrice(finalBid.getAmount());
        auction.setHighestBidderId(finalBid.getBidderId());
        auction.setWinnerId(finalBid.getBidderId());
        if (auction instanceof SealedBidAuction sealed) sealed.setExistingBids(savedBids);
        auctionRepository.save(auction);

        // CONCEPT [P5: HashSet] — each losing non-bot demo bidder receives only one historical result notice
        java.util.Map<Long, User> userById = new java.util.HashMap<>();
        for (User u : bidders) userById.put(u.getId(), u);
        java.util.Set<Long> notified = new java.util.HashSet<>();
        for (Bid bid : savedBids) {
            User u = userById.get(bid.getBidderId());
            if (u != null && !u.isBot() && !bid.getBidderId().equals(finalBid.getBidderId()) && notified.add(bid.getBidderId())) {
                notificationService.notify(bid.getBidderId(), com.bidglass.domain.enums.NotificationType.LOST,
                        auction.getId(), auction.getTitle(), finalBid.getAmount().toPlainString());
            }
        }
        User winnerUser = userById.get(finalBid.getBidderId());
        if (winnerUser != null && !winnerUser.isBot()) {
            notificationService.notify(finalBid.getBidderId(), com.bidglass.domain.enums.NotificationType.WON,
                    auction.getId(), auction.getTitle(), finalBid.getAmount().toPlainString());
        }
    }

    private Path resolveReferencePath(String relative) {
        Path direct = Path.of(relative);
        if (Files.exists(direct)) return direct;
        Path parent = Path.of("..", relative);
        if (Files.exists(parent)) return parent;
        return null;
    }
}
