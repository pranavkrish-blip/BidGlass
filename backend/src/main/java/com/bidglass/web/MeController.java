package com.bidglass.web;

import com.bidglass.domain.Auction;
import com.bidglass.domain.User;
import com.bidglass.domain.Watch;
import com.bidglass.dto.AuctionDtos.*;
import com.bidglass.exception.AuctionNotFoundException;
import com.bidglass.repository.AuctionRepository;
import com.bidglass.repository.WatchRepository;
import com.bidglass.service.AuctionService;
import com.bidglass.service.BidService;
import com.bidglass.service.NotificationService;
import com.bidglass.util.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/me")
@PreAuthorize("hasRole('USER')")
public class MeController {

    private final AuctionService auctionService;
    private final NotificationService notificationService;
    private final BidService bidService;
    private final WatchRepository watchRepository;
    private final AuctionRepository auctionRepository;

    public MeController(AuctionService auctionService,
                        NotificationService notificationService,
                        BidService bidService,
                        WatchRepository watchRepository,
                        AuctionRepository auctionRepository) {
        this.auctionService = auctionService;
        this.notificationService = notificationService;
        this.bidService = bidService;
        this.watchRepository = watchRepository;
        this.auctionRepository = auctionRepository;
    }

    @GetMapping("/bids")
    public ApiResponse<List<MyBidSummaryResponse>> myBids(@AuthenticationPrincipal User user) {
        return ApiResponse.ok(auctionService.getMyBids(user.getId()));
    }

    @GetMapping("/watchlist")
    public ApiResponse<List<WatchItemResponse>> watchlist(@AuthenticationPrincipal User user) {
        List<Watch> watches = watchRepository.findByUserIdOrderByCreatedAtDesc(user.getId());
        List<WatchItemResponse> result = new ArrayList<>();
        for (Watch w : watches) {
            Auction auction = auctionRepository.findById(w.getAuctionId()).orElse(null);
            if (auction != null) {
                result.add(new WatchItemResponse(auctionService.toSummary(auction), w.isRemindOnStart(), w.getCreatedAt()));
            }
        }
        return ApiResponse.ok(result);
    }

    @PostMapping("/watchlist/{auctionId}")
    @Transactional
    public ApiResponse<WatchStatusResponse> addWatch(
            @AuthenticationPrincipal User user,
            @PathVariable Long auctionId,
            @RequestParam(defaultValue = "false") boolean remind
    ) {
        if (!auctionRepository.existsById(auctionId)) {
            throw new AuctionNotFoundException("Auction not found.");
        }
        Watch watch = watchRepository.findByUserIdAndAuctionId(user.getId(), auctionId)
                .orElseGet(() -> new Watch(user.getId(), auctionId, remind));
        if (remind) {
            watch.setRemindOnStart(true);
        }
        watchRepository.save(watch);
        return ApiResponse.ok(new WatchStatusResponse(auctionId, true, watch.isRemindOnStart()),
                watch.isRemindOnStart() ? "Reminder set for start time." : "Added to your watchlist.");
    }

    @DeleteMapping("/watchlist/{auctionId}")
    @Transactional
    public ApiResponse<WatchStatusResponse> removeWatch(
            @AuthenticationPrincipal User user,
            @PathVariable Long auctionId
    ) {
        watchRepository.deleteByUserIdAndAuctionId(user.getId(), auctionId);
        return ApiResponse.ok(new WatchStatusResponse(auctionId, false, false), "Removed from your watchlist.");
    }

    @PutMapping("/auctions/{id}/autobid")
    public ApiResponse<AutoBidResponse> setAutoBid(
            @AuthenticationPrincipal User user,
            @PathVariable Long id,
            @Valid @RequestBody AutoBidRequest req
    ) {
        return ApiResponse.ok(bidService.configureAutoBid(id, user, req.maxAmount()), "Auto-bid saved.");
    }

    @DeleteMapping("/auctions/{id}/autobid")
    public ApiResponse<AutoBidResponse> cancelAutoBid(
            @AuthenticationPrincipal User user,
            @PathVariable Long id
    ) {
        return ApiResponse.ok(bidService.cancelAutoBid(id, user), "Auto-bid cancelled.");
    }

    @GetMapping("/notifications")
    public ApiResponse<Map<String, Object>> notifications(
            @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Page<NotificationResponse> paged = notificationService.getForUser(user.getId(), PageRequest.of(page, size));
        long unreadCount = notificationService.unreadCount(user.getId());
        return ApiResponse.ok(Map.of(
                "content", paged.getContent(),
                "totalElements", paged.getTotalElements(),
                "totalPages", paged.getTotalPages(),
                "unreadCount", unreadCount
        ));
    }

    @PostMapping("/notifications/{id}/read")
    public ApiResponse<NotificationResponse> markRead(
            @AuthenticationPrincipal User user,
            @PathVariable Long id
    ) {
        return ApiResponse.ok(notificationService.markRead(user.getId(), id));
    }

    @PostMapping("/notifications/read-all")
    public ApiResponse<Map<String, Integer>> markAllRead(@AuthenticationPrincipal User user) {
        int updated = notificationService.markAllRead(user.getId());
        return ApiResponse.ok(Map.of("updated", updated), "All notifications marked as read.");
    }
}
