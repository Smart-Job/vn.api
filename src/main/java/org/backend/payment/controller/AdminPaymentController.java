package org.backend.payment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.payment.dto.request.CallBillingFilterRequest;
import org.backend.payment.dto.request.AdminPaymentOrderFilterRequest;
import org.backend.common.exception.BadRequestException;
import org.backend.dashboard.DashboardPeriod;
import org.backend.payment.dto.response.CallBillingResponse;
import org.backend.payment.dto.response.PaymentOrderResponse;
import org.backend.payment.dto.response.PaymentReconciliationResponse;
import org.backend.payment.dto.response.PaymentStatsResponse;
import org.backend.payment.service.AdminPaymentService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;

/** Đơn thanh toán, phút gọi, thống kê, đối soát. Gói & đăng ký ở {@link AdminSubscriptionController}. Service kiểm lại quyền. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/payments")
@Tag(name = "[Admin] [Payment] APIs", description = "Subscription payment orders, call minutes, statistics, reconciliation")
public class AdminPaymentController {
    private final AdminPaymentService paymentService;

    @Operation(summary = "Search payment orders", description = "All companies; filter by companyId, status, gateway, code, created range and reviewRequired. Page is zero-based; size is clamped to 1..100.")
    @PostMapping("/orders/search") @PreAuthorize("hasAuthority('payment_admin_read')")
    public ResponseEntity<ApiResponse<PageResponse<PaymentOrderResponse>>> searchOrders(
            @RequestBody(required = false) AdminPaymentOrderFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.searchOrders(request), "PAYMENT_ORDER_LIST_SUCCESS"));
    }

    @Operation(summary = "Get payment order", description = "Order detail including raw gateway logs (IPN / Return / QueryDR).")
    @GetMapping("/orders/{code}") @PreAuthorize("hasAuthority('payment_admin_read')")
    public ResponseEntity<ApiResponse<PaymentOrderResponse>> getOrder(@PathVariable String code) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.getOrder(code), "PAYMENT_ORDER_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Re-query payment order", description = "Runs VNPay QueryDR now for a PENDING order; the result goes through the same processor as IPN. Audited.")
    @PostMapping("/orders/{code}/requery") @PreAuthorize("hasAuthority('payment_admin_wallet_adjust')")
    public ResponseEntity<ApiResponse<PaymentOrderResponse>> requery(@PathVariable String code) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.requery(code), "PAYMENT_ORDER_REQUERY_SUCCESS"));
    }

    @Operation(summary = "Payment reconciliation", description = "SUCCESS orders without subscription, usages vs publications / featured periods / call billings, overdue ACTIVE subscriptions; clean when all lists are empty.")
    @GetMapping("/reconciliation") @PreAuthorize("hasAuthority('payment_admin_read')")
    public ResponseEntity<ApiResponse<PaymentReconciliationResponse>> reconciliation() {
        return ResponseEntity.ok(ApiResponse.success(paymentService.reconciliation(), "PAYMENT_RECONCILIATION_SUCCESS"));
    }

    @Operation(summary = "Search call billings", description = "Online interview minutes per interview: reserved, charged against the plan quota, over quota. Filter by status, companyId, shortfallOnly.")
    @PostMapping("/call-billings/search") @PreAuthorize("hasAuthority('payment_admin_read')")
    public ResponseEntity<ApiResponse<PageResponse<CallBillingResponse>>> searchBillings(
            @RequestBody(required = false) CallBillingFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.searchBillings(request), "CALL_BILLING_LIST_SUCCESS"));
    }

    @Operation(summary = "Settle call billing", description = "Settles interview minutes with the current call duration when VideoSDK sync keeps failing. Idempotent; audited.")
    @PostMapping("/call-billings/{interviewId}/settle") @PreAuthorize("hasAuthority('payment_admin_wallet_adjust')")
    public ResponseEntity<ApiResponse<CallBillingResponse>> settle(@PathVariable Long interviewId) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.settle(interviewId), "CALL_BILLING_SETTLE_SUCCESS"));
    }

    @Operation(summary = "Payment statistics", description = "Dashboard: use dateFrom/dateTo (inclusive Vietnam dates) or groupBy=DAY/MONTH for a zero-filled revenueSeries; each point's count is VND. planPerformance includes on-sale paid plans with zero orders. activeCompaniesNow and ordersNeedingAttentionNow are current. Open /admin/payments/orders/search with needsAttention=true for the queue. Legacy from/to are instants [from,to) and cannot be mixed with calendar parameters.")
    @GetMapping("/stats") @PreAuthorize("hasAuthority('payment_admin_read')")
    public ResponseEntity<ApiResponse<PaymentStatsResponse>> stats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) DashboardPeriod.GroupBy groupBy) {
        if (dateFrom != null || dateTo != null || groupBy != null) {
            if (from != null || to != null) throw new BadRequestException("Choose calendar dates or instants, not both");
            return ResponseEntity.ok(ApiResponse.success(paymentService.dashboardStats(dateFrom, dateTo, groupBy),
                    "PAYMENT_STATS_SUCCESS"));
        }
        return ResponseEntity.ok(ApiResponse.success(paymentService.stats(from, to), "PAYMENT_STATS_SUCCESS"));
    }
}
