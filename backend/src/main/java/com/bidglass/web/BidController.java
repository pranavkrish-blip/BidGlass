package com.bidglass.web;

import com.bidglass.domain.User;
import com.bidglass.dto.AuctionDtos.BidResponse;
import com.bidglass.dto.AuctionDtos.PlaceBidRequest;
import com.bidglass.service.BidService;
import com.bidglass.util.ApiResponse;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auctions/{auctionId}/bids")
public class BidController {

    private final BidService bidService;

    public BidController(BidService bidService) {
        this.bidService = bidService;
    }

    @PostMapping
    @Operation(responses = {@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Bid accepted"), @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Auction is closed or bid conflicts with current state")})
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<ApiResponse<BidResponse>> placeBid(
            @PathVariable Long auctionId,
            @Valid @RequestBody PlaceBidRequest req,
            @AuthenticationPrincipal User user
    ) {
        BidResponse bid = bidService.placeBid(auctionId, user, req.amount());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(bid, "Bid placed."));
    }
}
