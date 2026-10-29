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
import org.backend.payment.dto.response.CompanySubscriptionDetailResponse;
import org.backend.payment.dto.response.CompanySubscriptionResponse;
import org.backend.payment.dto.response.SubscriptionPlanResponse;
import org.backend.payment.entity.BillingPeriod;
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

/** Mỗi API còn kiểm quyền chi tiết trong service (read / catalog_manage / wallet_adjust) và ghi audit khi thay đổi. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/subscriptions")
@PreAuthorize("hasAuthority('payment_admin_read')")
@Tag(name = "[Admin] [Subscription] APIs", description = "VIP plans, billing periods, company subscriptions and grants")
public class AdminSubscriptionController {
    private final AdminSubscriptionService service;

    @GetMapping("/plans")
    public ResponseEntity<ApiResponse<List<SubscriptionPlanResponse>>> plans() {
        return ResponseEntity.ok(ApiResponse.success(service.plans(), "SUBSCRIPTION_PLAN_LIST_SUCCESS"));
    }

    @Operation(summary = "Create plan", description = "Empty quota = unlimited")
    @PostMapping("/plans")
    public ResponseEntity<ApiResponse<SubscriptionPlanResponse>> createPlan(@Valid @RequestBody SubscriptionPlanRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.savePlan(null, request), "SUBSCRIPTION_PLAN_SAVE_SUCCESS"));
    }

    @Operation(summary = "Update plan", description = "Running subscriptions keep their snapshot; code cannot change")
    @PutMapping("/plans/{id}")
    public ResponseEntity<ApiResponse<SubscriptionPlanResponse>> updatePlan(@PathVariable Long id,
                                                                            @Valid @RequestBody SubscriptionPlanRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.savePlan(id, request), "SUBSCRIPTION_PLAN_SAVE_SUCCESS"));
    }

    @GetMapping("/periods")
    public ResponseEntity<ApiResponse<List<BillingPeriod>>> periods() {
        return ResponseEntity.ok(ApiResponse.success(service.periods(), "SUBSCRIPTION_PERIOD_LIST_SUCCESS"));
    }

    @PostMapping("/periods")
    public ResponseEntity<ApiResponse<BillingPeriod>> createPeriod(@Valid @RequestBody BillingPeriodRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.savePeriod(null, request), "SUBSCRIPTION_PERIOD_SAVE_SUCCESS"));
    }

    @PutMapping("/periods/{id}")
    public ResponseEntity<ApiResponse<BillingPeriod>> updatePeriod(@PathVariable Long id,
                                                                   @Valid @RequestBody BillingPeriodRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.savePeriod(id, request), "SUBSCRIPTION_PERIOD_SAVE_SUCCESS"));
    }

    @PostMapping("/search")
    public ResponseEntity<ApiResponse<PageResponse<CompanySubscriptionResponse>>> search(
            @RequestBody(required = false) SubscriptionFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.search(request), "SUBSCRIPTION_LIST_SUCCESS"));
    }

    @Operation(summary = "Company subscription", description = "Current plan, quotas and history of one company")
    @GetMapping("/companies/{companyId}")
    public ResponseEntity<ApiResponse<CompanySubscriptionDetailResponse>> company(@PathVariable Long companyId) {
        return ResponseEntity.ok(ApiResponse.success(service.company(companyId), "SUBSCRIPTION_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Grant plan", description = "Free grant / extension / upgrade with a mandatory reason (audited)")
    @PostMapping("/grant")
    public ResponseEntity<ApiResponse<CompanySubscriptionResponse>> grant(@Valid @RequestBody SubscriptionGrantRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.grant(request), "SUBSCRIPTION_GRANT_SUCCESS"));
    }
}
