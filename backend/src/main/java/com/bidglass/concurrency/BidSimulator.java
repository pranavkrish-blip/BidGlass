package com.bidglass.concurrency;

import com.bidglass.config.AppProperties;
import com.bidglass.domain.Auction;
import com.bidglass.domain.EnglishAuction;
import com.bidglass.domain.User;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.Role;
import com.bidglass.exception.AuctionException;
import com.bidglass.lab.LabModels.JvmInfo;
import com.bidglass.lab.LabModels.LabResult;
import com.bidglass.lab.LabModels.LabRow;
import com.bidglass.repository.AuctionRepository;
import com.bidglass.repository.BidRepository;
import com.bidglass.repository.UserRepository;
import com.bidglass.service.BidService;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Spawns concurrent bot threads with MIN/NORM/MAX thread priorities and joins them.
 * Supports both one-shot Benchmark Lab runs and toggleable live demo bidding when DEMO_MODE=true.
 * // CONCEPT [P4: Thread creation] — spawns explicit bot Threads
 * // CONCEPT [P4: Thread priorities] — assigns MIN_PRIORITY, NORM_PRIORITY, MAX_PRIORITY (scheduler hint only)
 * // CONCEPT [P4: join()] — calls bot.join() on every worker during Benchmark Lab and demo stop
 */
@Component
public class BidSimulator {

    private static final Logger log = LoggerFactory.getLogger(BidSimulator.class);
    private static final int MAX_BOT_BIDS_PER_AUCTION = 25;

    private final BidService bidService;
    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final UserRepository userRepository;
    private final AppProperties appProperties;

    private volatile boolean liveRunning = false;
    private final List<Thread> liveThreads = new ArrayList<>();

    public BidSimulator(BidService bidService,
                        AuctionRepository auctionRepository,
                        BidRepository bidRepository,
                        UserRepository userRepository,
                        AppProperties appProperties) {
        this.bidService = bidService;
        this.auctionRepository = auctionRepository;
        this.bidRepository = bidRepository;
        this.userRepository = userRepository;
        this.appProperties = appProperties;
    }

    public synchronized boolean isLiveDemoRunning() {
        return liveRunning && liveThreads.stream().anyMatch(Thread::isAlive);
    }

    public synchronized boolean startLiveDemo() {
        if (!appProperties.isDemoMode()) {
            throw new AuctionException("VALIDATION_ERROR", "Demo mode is disabled in this environment.");
        }
        if (isLiveDemoRunning()) {
            return false;
        }
        stopLiveDemo();

        List<User> bots = ensureBotUsers();
        liveRunning = true;

        int workerCount = Math.min(3, bots.size());
        for (int i = 0; i < workerCount; i++) {
            final int idx = i;
            Thread thread = new Thread(() -> runDemoWorker(bots, idx), "demo-bidder-" + i);
            thread.setDaemon(true);
            // CONCEPT [P4: Thread priorities] — mixed priorities across background demo bidders (hint only)
            thread.setPriority(switch (i % 3) {
                case 0 -> Thread.MIN_PRIORITY;
                case 1 -> Thread.NORM_PRIORITY;
                default -> Thread.MAX_PRIORITY;
            });
            liveThreads.add(thread);
            thread.start();
        }
        log.info("Started {} live demo bidder threads", workerCount);
        return true;
    }

    @PreDestroy
    public synchronized boolean stopLiveDemo() {
        boolean wasRunning = liveRunning || !liveThreads.isEmpty();
        liveRunning = false;
        for (Thread thread : liveThreads) {
            thread.interrupt();
        }
        for (Thread thread : liveThreads) {
            try {
                // CONCEPT [P4: join()] — wait for demo bot thread shutdown so zero threads leak
                thread.join(2000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        liveThreads.clear();
        if (wasRunning) {
            log.info("Stopped live demo bidder threads");
        }
        return wasRunning;
    }

    private void runDemoWorker(List<User> bots, int workerIdx) {
        while (liveRunning) {
            try {
                long delayMs = ThreadLocalRandom.current().nextLong(8000L, 25001L);
                Thread.sleep(delayMs);
                if (!liveRunning) {
                    break;
                }
                placeSingleDemoBid(bots, workerIdx);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception ex) {
                log.debug("Demo bidder {} cycle skipped: {}", workerIdx, ex.getMessage());
            }
        }
    }

    private void placeSingleDemoBid(List<User> bots, int workerIdx) {
        Instant now = Instant.now();
        List<Auction> live = auctionRepository.findByStatus(AuctionStatus.LIVE, org.springframework.data.domain.Pageable.unpaged())
                .getContent();
        if (live.isEmpty()) return;

        Map<Long, User> usersById = new HashMap<>();
        for (User u : userRepository.findAll()) {
            usersById.put(u.getId(), u);
        }

        List<EnglishAuction> eligible = new ArrayList<>();
        for (Auction auction : live) {
            if (!(auction instanceof EnglishAuction english)) continue;
            if (!english.getEndTime().isAfter(now.plusSeconds(10))) continue;
            if (bidRepository.countByAuctionId(english.getId()) > MAX_BOT_BIDS_PER_AUCTION) continue;

            Long leaderId = english.getHighestBidderId();
            if (leaderId != null) {
                User leader = usersById.get(leaderId);
                // Bots never unfairly outbid a real (non-bot) user currently leading
                if (leader != null && !leader.isBot()) continue;
            }
            eligible.add(english);
        }

        if (eligible.isEmpty()) return;
        EnglishAuction target = eligible.get(ThreadLocalRandom.current().nextInt(eligible.size()));

        List<User> candidateBots = bots.stream()
                .filter(b -> !b.getId().equals(target.getHighestBidderId()))
                .toList();
        if (candidateBots.isEmpty()) return;

        User bot = candidateBots.get((workerIdx + ThreadLocalRandom.current().nextInt(candidateBots.size())) % candidateBots.size());
        BigDecimal nextOffer = target.getHighestBidderId() == null
                ? target.getStartPrice()
                : target.getCurrentPrice().add(target.getMinIncrement());
        try {
            bidService.placeBid(target.getId(), bot, nextOffer);
        } catch (AuctionException ignored) {
            // Concurrent bid or closed state is expected
        }
    }

    private List<User> ensureBotUsers() {
        List<User> existing = userRepository.findAll().stream()
                .filter(User::isBot)
                .toList();
        if (!existing.isEmpty()) {
            return existing;
        }
        String[][] defaults = {
                {"Diya Nair", "diya.nair@demo.bidglass"},
                {"Kabir Verma", "kabir.verma@demo.bidglass"},
                {"Meera Joshi", "meera.joshi@demo.bidglass"}
        };
        List<User> created = new ArrayList<>();
        for (String[] row : defaults) {
            User bot = new User(row[0], row[1], "BotOnly@12345", Role.USER);
            bot.setBot(true);
            created.add(userRepository.save(bot));
        }
        return created;
    }

    public LabResult simulate(int botCount) throws InterruptedException {
        int bots = Math.max(3, Math.min(30, botCount));

        // Create an isolated sandbox auction so real auctions aren't polluted
        User simAdmin = userRepository.findByEmail("admin@bidglass.local")
                .orElseGet(() -> userRepository.save(new User("Sim Admin", "sim-admin@bidglass.local", "hash", Role.ADMIN)));

        EnglishAuction simAuction = new EnglishAuction();
        simAuction.setTitle("Simulator Target #" + System.currentTimeMillis());
        simAuction.setDescription("Temporary auction created by Benchmark Lab BidSimulator.");
        simAuction.setCategory("Gadgets");
        simAuction.setStartPrice(new BigDecimal("1000.00"));
        simAuction.setCurrentPrice(new BigDecimal("1000.00"));
        simAuction.setMinIncrement(new BigDecimal("50.00"));
        simAuction.setStartTime(Instant.now().minus(5, ChronoUnit.MINUTES));
        simAuction.setEndTime(Instant.now().plus(15, ChronoUnit.MINUTES));
        simAuction.setStatus(AuctionStatus.LIVE);
        simAuction.setCreatedById(simAdmin.getId());
        Long auctionId = auctionRepository.save(simAuction).getId();

        List<User> botUsers = new ArrayList<>(bots);
        for (int i = 0; i < bots; i++) {
            String email = "bot-" + i + "@bidglass.sim";
            User bot = userRepository.findByEmail(email)
                    .orElseGet(() -> {
                        User created = new User("SimBot " + email.substring(0, 5), email, "hash", Role.USER);
                        created.setBot(true);
                        return userRepository.save(created);
                    });
            botUsers.add(bot);
        }

        AtomicInteger accepted = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        List<Thread> threads = new ArrayList<>(bots);

        long startNs = System.nanoTime();
        for (int i = 0; i < bots; i++) {
            final int idx = i;
            final User botUser = botUsers.get(i);
            Thread t = new Thread(() -> {
                for (int round = 0; round < 3; round++) {
                    BigDecimal offer = BigDecimal.valueOf(1000L + (round * bots + idx) * 50L);
                    try {
                        bidService.placeBid(auctionId, botUser, offer);
                        accepted.incrementAndGet();
                    } catch (Exception ex) {
                        rejected.incrementAndGet();
                    }
                }
            }, "bid-bot-" + i);

            // CONCEPT [P4: Thread priorities] — assign MIN, NORM, MAX priorities across bots (hint only)
            int prio = switch (i % 3) {
                case 0 -> Thread.MIN_PRIORITY;
                case 1 -> Thread.NORM_PRIORITY;
                default -> Thread.MAX_PRIORITY;
            };
            t.setPriority(prio);
            threads.add(t);
            t.start();
        }

        // CONCEPT [P4: join()] — wait for all bot threads to finish before reading final auction price
        for (Thread t : threads) {
            t.join();
        }
        double elapsedMs = Math.round(((System.nanoTime() - startNs) / 1_000_000.0) * 1000.0) / 1000.0;

        EnglishAuction finalState = (EnglishAuction) auctionRepository.findById(auctionId).orElseThrow();
        LabRow row = new LabRow(
                "Concurrent Bots (" + bots + " threads x 3 rounds)",
                elapsedMs, 0, elapsedMs, elapsedMs,
                String.format("accepted=%d, rejected=%d, finalPrice=₹%s",
                        accepted.get(), rejected.get(), finalState.getCurrentPrice().toPlainString())
        );

        return new LabResult("simulate", bots, 1, List.of(row), JvmInfo.current());
    }
}
