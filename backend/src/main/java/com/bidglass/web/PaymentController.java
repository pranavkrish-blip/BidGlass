package com.bidglass.web;

import com.bidglass.domain.User;
import com.bidglass.dto.PaymentDtos.PaymentSessionResponse;
import com.bidglass.service.PaymentService;
import com.bidglass.util.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auctions/{auctionId}/payment")
@PreAuthorize("hasRole('USER')")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/start")
    public ApiResponse<PaymentSessionResponse> start(
            @PathVariable Long auctionId,
            @AuthenticationPrincipal User user
    ) {
        return ApiResponse.ok(paymentService.startOrGetPayment(auctionId, user), "Payment session ready.");
    }

    @GetMapping
    public ApiResponse<PaymentSessionResponse> get(
            @PathVariable Long auctionId,
            @AuthenticationPrincipal User user
    ) {
        return ApiResponse.ok(paymentService.getPayment(auctionId, user));
    }

    @PostMapping("/confirm")
    public ApiResponse<PaymentSessionResponse> confirm(
            @PathVariable Long auctionId,
            @AuthenticationPrincipal User user
    ) {
        return ApiResponse.ok(paymentService.confirmPayment(auctionId, user), "Payment report recorded. UPI settlement is not verified by BidGlass.");
    }
}
