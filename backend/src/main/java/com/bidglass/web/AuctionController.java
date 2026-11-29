package com.bidglass.web;

import com.bidglass.domain.User;
import com.bidglass.dto.AuctionDtos.AuctionDetailResponse;
import com.bidglass.dto.AuctionDtos.AuctionSummaryResponse;
import com.bidglass.dto.AuctionDtos.BidListResponse;
import com.bidglass.service.AuctionService;
import com.bidglass.util.ApiResponse;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/auctions")
public class AuctionController {

    private final AuctionService auctionService;

    public AuctionController(AuctionService auctionService) {
        this.auctionService = auctionService;
    }

    @GetMapping
    public ApiResponse<Page<AuctionSummaryResponse>> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "ending") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "false") boolean includeHidden,
            @AuthenticationPrincipal User currentUser
    ) {
        boolean adminView = includeHidden && currentUser != null
                && currentUser.getRole() == com.bidglass.domain.enums.Role.ADMIN;
        return ApiResponse.ok(auctionService.listAuctions(q, category, status, sort, page, size, adminView));
    }

    @GetMapping("/trending")
    public ApiResponse<List<AuctionSummaryResponse>> trending(
            @RequestParam(defaultValue = "12") int limit
    ) {
        return ApiResponse.ok(auctionService.getTrendingAuctions(limit));
    }

    @GetMapping("/{id}")
    public ApiResponse<AuctionDetailResponse> detail(
            @PathVariable Long id,
            @AuthenticationPrincipal User currentUser
    ) {
        return ApiResponse.ok(auctionService.getAuctionDetail(id, currentUser));
    }

    @GetMapping("/{id}/bids")
    public ApiResponse<BidListResponse> bids(
            @PathVariable Long id,
            @AuthenticationPrincipal User currentUser
    ) {
        return ApiResponse.ok(auctionService.getBidsForAuction(id, currentUser));
    }

    @GetMapping("/{id}/related")
    public ApiResponse<java.util.List<AuctionSummaryResponse>> related(
            @PathVariable Long id,
            @AuthenticationPrincipal User currentUser
    ) {
        return ApiResponse.ok(auctionService.getRelatedAuctions(id, currentUser));
    }
}
