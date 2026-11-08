package org.backend.payment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.payment.dto.request.CreatePaymentOrderRequest;
import org.backend.payment.dto.response.CompanySubscriptionResponse;
import org.backend.payment.dto.response.PaymentOrderResponse;
import org.backend.payment.dto.response.PostPaymentResultResponse;
import org.backend.payment.dto.response.PostStatsResponse;
import org.backend.payment.dto.response.SubscriptionOverviewResponse;
import org.backend.payment.dto.response.SubscriptionPlanResponse;
import org.backend.payment.dto.response.SubscriptionQuoteResponse;
import org.backend.payment.service.PaymentOrderService;
import org.backend.payment.service.PostPublishingService;
import org.backend.payment.service.PostStatsService;
import org.backend.payment.service.SubscriptionService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.time.Instant;

/** Gói VIP của công ty: xem gói & hạn mức, báo giá, mua / gia hạn / nâng cấp; dùng lượt nổi bật và xem hiệu quả tin. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/employer")
@PreAuthorize("hasRole('EMPLOYER')")
@Tag(name = "[Employer] [Subscription] APIs", description = "Company VIP plans, quotas and plan purchase")
public class EmployerSubscriptionController {
    private final SubscriptionService subscriptionService;
    private final PaymentOrderService orderService;
    private final PostPublishingService publishingService;
    private final PostStatsService statsService;

    @Operation(summary = "Plans", description = "Active plans with prices per billing period; marks the current plan and what can be bought now")
    @GetMapping("/subscription/plans")
    public ResponseEntity<ApiResponse<List<SubscriptionPlanResponse>>> plans() {
        return ResponseEntity.ok(ApiResponse.success(subscriptionService.plans(), "SUBSCRIPTION_PLAN_LIST_SUCCESS"));
    }

    @Operation(summary = "Current plan", description = "Effective plan, current cycle and used / remaining quotas")
    @GetMapping("/subscription")
    public ResponseEntity<ApiResponse<SubscriptionOverviewResponse>> current() {
        return ResponseEntity.ok(ApiResponse.success(subscriptionService.overview(), "SUBSCRIPTION_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Quote", description = "NEW / RENEW / UPGRADE price with discount and remaining-value credit")
    @GetMapping("/subscription/quote")
    public ResponseEntity<ApiResponse<SubscriptionQuoteResponse>> quote(@RequestParam String planCode,
                                                                        @RequestParam Integer months) {
        return ResponseEntity.ok(ApiResponse.success(subscriptionService.quote(planCode, months), "SUBSCRIPTION_QUOTE_SUCCESS"));
    }

    @Operation(summary = "Buy plan", description = "Creates a payment order from the server quote; returns paymentUrl")
    @PostMapping("/subscription/orders")
    public ResponseEntity<ApiResponse<PaymentOrderResponse>> createOrder(@Valid @RequestBody CreatePaymentOrderRequest request,
                                                                         HttpServletRequest http) {
        return ResponseEntity.ok(ApiResponse.success(orderService.create(request, http.getRemoteAddr()),
                "PAYMENT_ORDER_CREATE_SUCCESS"));
    }

    @GetMapping("/subscription/history")
    public ResponseEntity<ApiResponse<List<CompanySubscriptionResponse>>> history(
            @RequestParam(required = false) Instant createdFrom,
            @RequestParam(required = false) Instant createdTo) {
        return ResponseEntity.ok(ApiResponse.success(subscriptionService.history(createdFrom, createdTo), "SUBSCRIPTION_HISTORY_SUCCESS"));
    }

    @Operation(summary = "Feature post", description = "Uses one featured slot of the current cycle")
    @PostMapping("/posts/{id}/feature")
    public ResponseEntity<ApiResponse<PostPaymentResultResponse>> feature(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(publishingService.feature(id), "POST_FEATURE_SUCCESS"));
    }

    @Operation(summary = "Post stats", description = "Impressions / views / applications, split by featured periods")
    @GetMapping("/posts/{id}/stats")
    public ResponseEntity<ApiResponse<PostStatsResponse>> stats(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(statsService.stats(id), "POST_STATS_SUCCESS"));
    }
}
