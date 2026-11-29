package com.bidglass.web;

import com.bidglass.dto.AuctionDtos.PlatformLeaderboardEntry;
import com.bidglass.service.AuctionService;
import com.bidglass.util.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/leaderboard")
public class LeaderboardController {

    private final AuctionService auctionService;

    public LeaderboardController(AuctionService auctionService) {
        this.auctionService = auctionService;
    }

    @GetMapping
    public ApiResponse<List<PlatformLeaderboardEntry>> leaderboard() {
        return ApiResponse.ok(auctionService.getGlobalLeaderboard());
    }
}
