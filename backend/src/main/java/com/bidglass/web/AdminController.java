package com.bidglass.web;

import com.bidglass.concurrency.BidSimulator;
import com.bidglass.config.AppProperties;
import com.bidglass.domain.Auction;
import com.bidglass.domain.EnglishAuction;
import com.bidglass.domain.SealedBidAuction;
import com.bidglass.domain.User;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.AuctionType;
import com.bidglass.domain.enums.NotificationType;
import com.bidglass.dto.AuctionDtos.AuctionSummaryResponse;
import com.bidglass.dto.AuctionDtos.CreateAuctionRequest;
import com.bidglass.dto.AuctionDtos.UpdateAuctionRequest;
import com.bidglass.dto.AuthDtos.UserResponse;
import com.bidglass.exception.AuctionException;
import com.bidglass.exception.AuctionNotFoundException;
import com.bidglass.exception.InvalidImportDataException;
import com.bidglass.repository.AuctionRepository;
import com.bidglass.repository.BidRepository;
import com.bidglass.repository.UserRepository;
import com.bidglass.service.ClosingService;
import com.bidglass.service.EventPublisher;
import com.bidglass.service.ImportService;
import com.bidglass.service.NotificationService;
import com.bidglass.util.ApiResponse;
import com.bidglass.util.AuditLogFormatter;
import com.bidglass.util.Metrics;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private static final Logger log = LoggerFactory.getLogger(AdminController.class);

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final UserRepository userRepository;
    private final ClosingService closingService;
    private final ImportService importService;
    private final NotificationService notificationService;
    private final EventPublisher eventPublisher;
    private final BidSimulator bidSimulator;
    private final AppProperties appProperties;

    public AdminController(AuctionRepository auctionRepository,
                           BidRepository bidRepository,
                           UserRepository userRepository,
                           ClosingService closingService,
                           ImportService importService,
                           NotificationService notificationService,
                           EventPublisher eventPublisher,
                           BidSimulator bidSimulator,
                           AppProperties appProperties) {
        this.auctionRepository = auctionRepository;
        this.bidRepository = bidRepository;
        this.userRepository = userRepository;
        this.closingService = closingService;
        this.importService = importService;
        this.notificationService = notificationService;
        this.eventPublisher = eventPublisher;
        this.bidSimulator = bidSimulator;
        this.appProperties = appProperties;
    }

    @GetMapping("/dashboard")
    public ApiResponse<Map<String, Object>> dashboard() {
        return ApiResponse.ok(Map.of(
                "liveCount", auctionRepository.countByStatus(AuctionStatus.LIVE),
                "scheduledCount", auctionRepository.countByStatus(AuctionStatus.SCHEDULED),
                "endedCount", auctionRepository.countByStatus(AuctionStatus.ENDED),
                "totalAuctions", auctionRepository.count(),
                "totalUsers", userRepository.count(),
                "totalBids", bidRepository.count(),
                "sessionBids", Metrics.getTotalBids(),
                "recentActivity", eventPublisher.getRecentActivityFeed(),
                "demoMode", appProperties.isDemoMode(),
                "demoBotsRunning", bidSimulator.isLiveDemoRunning()
        ));
    }

    @GetMapping("/demo/status")
    public ApiResponse<Map<String, Object>> demoStatus() {
        return ApiResponse.ok(Map.of(
                "demoMode", appProperties.isDemoMode(),
                "running", bidSimulator.isLiveDemoRunning()
        ));
    }

    @PostMapping("/demo/start")
    public ApiResponse<Map<String, Object>> startDemo(@AuthenticationPrincipal User admin) {
        boolean started = bidSimulator.startLiveDemo();
        log.info(AuditLogFormatter.formatAdminAction("DEMO_BOTS_START", admin.getId(), "started=" + started));
        return ApiResponse.ok(Map.of(
                "demoMode", appProperties.isDemoMode(),
                "running", bidSimulator.isLiveDemoRunning()
        ), started ? "Demo bidders started." : "Demo bidders are already running.");
    }

    @PostMapping("/demo/stop")
    public ApiResponse<Map<String, Object>> stopDemo(@AuthenticationPrincipal User admin) {
        boolean stopped = bidSimulator.stopLiveDemo();
        log.info(AuditLogFormatter.formatAdminAction("DEMO_BOTS_STOP", admin.getId(), "stopped=" + stopped));
        return ApiResponse.ok(Map.of(
                "demoMode", appProperties.isDemoMode(),
                "running", bidSimulator.isLiveDemoRunning()
        ), stopped ? "Demo bidders stopped." : "Demo bidders are not running.");
    }

    @PostMapping("/auctions")
    public ResponseEntity<ApiResponse<AuctionSummaryResponse>> createAuction(
            @Valid @RequestBody CreateAuctionRequest req,
            @AuthenticationPrincipal User admin
    ) {
        if (!req.endTime().isAfter(req.startTime())) {
            throw new AuctionException("VALIDATION_ERROR", "End time must be after start time.");
        }

        Auction auction = (req.type() == AuctionType.SEALED_BID) ? new SealedBidAuction() : new EnglishAuction();
        auction.setTitle(req.title().trim());
        auction.setDescription(req.description().trim());
        auction.setCategory(req.category().trim());
        auction.setStartPrice(req.startPrice());
        auction.setCurrentPrice(req.startPrice());
        auction.setMinIncrement(req.minIncrement());
        auction.setStartTime(req.startTime());
        auction.setEndTime(req.endTime());
        auction.setImageUrl(req.imageUrl() != null && !req.imageUrl().isBlank()
                ? req.imageUrl().trim()
                : null);
        auction.setCreatedById(admin.getId());
        auction.setStatus(req.startTime().isAfter(Instant.now()) ? AuctionStatus.SCHEDULED : AuctionStatus.LIVE);

        Auction saved = auctionRepository.save(auction);
        log.info(AuditLogFormatter.formatAdminAction("CREATE_AUCTION", admin.getId(), "id=" + saved.getId()));
        if (saved.getStatus() == AuctionStatus.LIVE) {
            eventPublisher.publishNewItem(saved.getId(), saved.getTitle());
        }

        // Notify users of new item (best-effort)
        for (User u : userRepository.findAll()) {
            if (!u.isAdmin()) {
                notificationService.notify(u.getId(), NotificationType.NEW_ITEM, saved.getId(), saved.getTitle());
            }
        }

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(AuctionSummaryResponse.from(saved, 0), "Item saved."));
    }

    @PutMapping("/auctions/{id}")
    public ApiResponse<AuctionSummaryResponse> updateAuction(
            @PathVariable Long id,
            @Valid @RequestBody UpdateAuctionRequest req,
            @AuthenticationPrincipal User admin
    ) {
        Auction auction = auctionRepository.findById(id)
                .orElseThrow(() -> new AuctionNotFoundException("Auction not found."));

        auction.setTitle(req.title().trim());
        auction.setDescription(req.description().trim());
        auction.setCategory(req.category().trim());
        if (req.imageUrl() != null) {
            auction.setImageUrl(req.imageUrl().trim());
        }
        if (!bidRepository.existsByAuctionId(id)) {
            if (req.startPrice() != null) {
                auction.setStartPrice(req.startPrice());
                auction.setCurrentPrice(req.startPrice());
            }
            if (req.minIncrement() != null) {
                auction.setMinIncrement(req.minIncrement());
            }
        }
        if (req.startTime() != null) auction.setStartTime(req.startTime());
        if (req.endTime() != null) auction.setEndTime(req.endTime());

        Auction saved = auctionRepository.save(auction);
        log.info(AuditLogFormatter.formatAdminAction("UPDATE_AUCTION", admin.getId(), "id=" + id));
        return ApiResponse.ok(AuctionSummaryResponse.from(saved, bidRepository.countByAuctionId(id)), "Item saved.");
    }

    public record AuctionVisibilityRequest(boolean hiddenFromPublic) {}

    @PostMapping("/auctions/{id}/visibility")
    public ApiResponse<AuctionSummaryResponse> setAuctionVisibility(
            @PathVariable Long id,
            @RequestBody AuctionVisibilityRequest request,
            @AuthenticationPrincipal User admin
    ) {
        Auction auction = auctionRepository.findById(id)
                .orElseThrow(() -> new AuctionNotFoundException("Auction not found."));
        if (auction.getStatus() != AuctionStatus.ENDED) {
            throw new AuctionException("CONFLICT", "Only ended auctions can be hidden from public listings.");
        }
        auction.setHiddenFromPublic(request.hiddenFromPublic());
        Auction saved = auctionRepository.save(auction);
        if (request.hiddenFromPublic()) {
            eventPublisher.hideAuctionActivity(id);
        }
        log.info(AuditLogFormatter.formatAdminAction("SET_AUCTION_VISIBILITY", admin.getId(),
                "id=" + id + ",hidden=" + request.hiddenFromPublic()));
        return ApiResponse.ok(AuctionSummaryResponse.from(saved, bidRepository.countByAuctionId(id)),
                request.hiddenFromPublic() ? "Auction hidden from public listings." : "Auction shown in public listings.");
    }

    @DeleteMapping("/auctions/{id}")
    @Operation(responses = {@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Auction has bids and cannot be deleted")})
    public ApiResponse<Void> deleteAuction(@PathVariable Long id, @AuthenticationPrincipal User admin) {
        Auction auction = auctionRepository.findById(id)
                .orElseThrow(() -> new AuctionNotFoundException("Auction not found."));

        if (bidRepository.existsByAuctionId(id)) {
            throw new AuctionException("CONFLICT", "Cannot delete an auction that already has bids. Close it instead.");
        }

        auctionRepository.delete(auction);
        log.info(AuditLogFormatter.formatAdminAction("DELETE_AUCTION", admin.getId(), "id=" + id));
        return ApiResponse.ok(null, "Item deleted.");
    }

    @PostMapping("/auctions/{id}/close")
    public ApiResponse<AuctionSummaryResponse> closeAuction(@PathVariable Long id, @AuthenticationPrincipal User admin) {
        Auction closed = closingService.closeManually(id);
        log.info(AuditLogFormatter.formatAdminAction("CLOSE_AUCTION", admin.getId(), "id=" + id));
        return ApiResponse.ok(AuctionSummaryResponse.from(closed, bidRepository.countByAuctionId(id)), "Auction closed.");
    }

    @PostMapping(value = "/auctions/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Map<String, Object>> importAuctions(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal User admin
    ) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new InvalidImportDataException("Please select a CSV file to import.", 1);
        }
        String name = file.getOriginalFilename();
        if (name != null && !name.toLowerCase().endsWith(".csv")) {
            throw new InvalidImportDataException("Only .csv files are supported.", 1);
        }

        List<Auction> imported = importService.importCsv(file.getInputStream(), admin.getId());
        log.info(AuditLogFormatter.formatAdminAction("IMPORT_CSV", admin.getId(), "count=" + imported.size()));

        return ApiResponse.ok(Map.of(
                "importedCount", imported.size(),
                "ids", imported.stream().map(Auction::getId).toList()
        ), "Imported " + imported.size() + " items.");
    }

    @GetMapping("/auctions/export")
    public ResponseEntity<String> exportAuctions() {
        String csv = importService.exportCsv(auctionRepository.findAll());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"bidglass-auctions.csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(csv);
    }

    @GetMapping("/users")
    public ApiResponse<List<UserResponse>> listUsers() {
        List<UserResponse> users = userRepository.findAll().stream()
                .map(UserResponse::from)
                .toList();
        return ApiResponse.ok(users);
    }
}
