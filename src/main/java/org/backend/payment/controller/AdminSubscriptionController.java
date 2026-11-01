package org.backend.payment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.payment.dto.request.BillingPeriodRequest;
import org.backend.payment.dto.request.SubscriptionFilterRequest;
import org.backend.payment.dto.request.SubscriptionGrantRequest;
import org.backend.payment.dto.request.SubscriptionPlanRequest;
import org.backend.payment.dto.response.BillingPeriodResponse;
import org.backend.payment.dto.response.CompanySubscriptionDetailResponse;
import org.backend.payment.dto.response.CompanySubscriptionResponse;
import org.backend.payment.dto.response.SubscriptionPlanResponse;
import org.backend.payment.service.AdminSubscriptionService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Gói, kỳ mua, đăng ký của công ty, tặng gói. Service kiểm lại quyền và ghi audit khi thay đổi. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/subscriptions")
@Tag(name = "[Admin] [Subscription] APIs", description = "VIP plans, billing periods, company subscriptions and grants")
public class AdminSubscriptionController {
    private final AdminSubscriptionService service;

    @Operation(summary = "List subscription plans", description = "All plans including inactive ones, with prices for each active billing period.")
    @GetMapping("/plans") @PreAuthorize("hasAuthority('payment_admin_read')")
    public ResponseEntity<ApiResponse<List<SubscriptionPlanResponse>>> plans() {
        return ResponseEntity.ok(ApiResponse.success(service.plans(), "SUBSCRIPTION_PLAN_LIST_SUCCESS"));
    }

    @Operation(summary = "Create subscription plan", description = "Creates a paid plan (monthly price >= 10,000 VND). Empty quota = unlimited. Audited.")
    @PostMapping("/plans") @PreAuthorize("hasAuthority('payment_admin_catalog_manage')")
    public ResponseEntity<ApiResponse<SubscriptionPlanResponse>> createPlan(@Valid @RequestBody SubscriptionPlanRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.savePlan(null, request), "SUBSCRIPTION_PLAN_SAVE_SUCCESS"));
    }

    @Operation(summary = "Update subscription plan", description = "Full replacement; code cannot change; the Free plan stays 0 VND and active. Running subscriptions keep their snapshot. Audited.")
    @PutMapping("/plans/{id}") @PreAuthorize("hasAuthority('payment_admin_catalog_manage')")
    public ResponseEntity<ApiResponse<SubscriptionPlanResponse>> updatePlan(@PathVariable Long id,
                                                                            @Valid @RequestBody SubscriptionPlanRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.savePlan(id, request), "SUBSCRIPTION_PLAN_SAVE_SUCCESS"));
    }

    @Operation(summary = "List billing periods", description = "Purchasable month counts and their discount, including inactive ones.")
    @GetMapping("/periods") @PreAuthorize("hasAuthority('payment_admin_read')")
    public ResponseEntity<ApiResponse<List<BillingPeriodResponse>>> periods() {
        return ResponseEntity.ok(ApiResponse.success(service.periods(), "SUBSCRIPTION_PERIOD_LIST_SUCCESS"));
    }

    @Operation(summary = "Create billing period", description = "months 1..36 (unique), discountPercent 0..90. Audited.")
    @PostMapping("/periods") @PreAuthorize("hasAuthority('payment_admin_catalog_manage')")
    public ResponseEntity<ApiResponse<BillingPeriodResponse>> createPeriod(@Valid @RequestBody BillingPeriodRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.savePeriod(null, request), "SUBSCRIPTION_PERIOD_SAVE_SUCCESS"));
    }

    @Operation(summary = "Update billing period", description = "Change discount or active flag; months must stay unique. Existing orders keep their price. Audited.")
    @PutMapping("/periods/{id}") @PreAuthorize("hasAuthority('payment_admin_catalog_manage')")
    public ResponseEntity<ApiResponse<BillingPeriodResponse>> updatePeriod(@PathVariable Long id,
                                                                           @Valid @RequestBody BillingPeriodRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.savePeriod(id, request), "SUBSCRIPTION_PERIOD_SAVE_SUCCESS"));
    }

    @Operation(summary = "Search subscriptions", description = "Filter by companyId, planCode, status and expiringWithinDays. Page is zero-based; size is clamped to 1..100.")
    @PostMapping("/search") @PreAuthorize("hasAuthority('payment_admin_read')")
    public ResponseEntity<ApiResponse<PageResponse<CompanySubscriptionResponse>>> search(
            @RequestBody(required = false) SubscriptionFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.search(request), "SUBSCRIPTION_LIST_SUCCESS"));
    }

    @Operation(summary = "Get company subscription", description = "Effective plan, current-cycle quotas and subscription history of one company.")
    @GetMapping("/companies/{companyId}") @PreAuthorize("hasAuthority('payment_admin_read')")
    public ResponseEntity<ApiResponse<CompanySubscriptionDetailResponse>> company(@PathVariable Long companyId) {
        return ResponseEntity.ok(ApiResponse.success(service.company(companyId), "SUBSCRIPTION_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Grant subscription", description = "Free grant: new plan, extension of the same plan or immediate upgrade; never a mid-term downgrade. Requires a reason; audited.")
    @PostMapping("/grant") @PreAuthorize("hasAuthority('payment_admin_wallet_adjust')")
    public ResponseEntity<ApiResponse<CompanySubscriptionResponse>> grant(@Valid @RequestBody SubscriptionGrantRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.grant(request), "SUBSCRIPTION_GRANT_SUCCESS"));
    }
}
