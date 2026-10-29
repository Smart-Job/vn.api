package org.backend.payment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.payment.dto.request.CallBillingFilterRequest;
import org.backend.payment.dto.request.PaymentOrderFilterRequest;
import org.backend.payment.dto.response.PaymentOrderResponse;
import org.backend.payment.dto.response.PaymentReconciliationResponse;
import org.backend.payment.dto.response.PaymentStatsResponse;
import org.backend.payment.entity.InterviewCallBilling;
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

/** Đơn thanh toán, phút gọi, thống kê, đối soát. Gói & đăng ký ở {@link AdminSubscriptionController}. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/payments")
@PreAuthorize("hasAuthority('payment_admin_read')")
@Tag(name = "[Admin] [Payment] APIs", description = "Subscription payment orders, call minutes, statistics, reconciliation")
public class AdminPaymentController {
    private final AdminPaymentService paymentService;

    @PostMapping("/orders/search")
    public ResponseEntity<ApiResponse<PageResponse<PaymentOrderResponse>>> searchOrders(
            @RequestBody(required = false) PaymentOrderFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.searchOrders(request), "PAYMENT_ORDER_LIST_SUCCESS"));
    }

    @Operation(summary = "Order detail", description = "Includes raw gateway logs (IPN / Return / QueryDR)")
    @GetMapping("/orders/{code}")
    public ResponseEntity<ApiResponse<PaymentOrderResponse>> getOrder(@PathVariable String code) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.getOrder(code), "PAYMENT_ORDER_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Re-query gateway", description = "Runs QueryDR now for a PENDING order")
    @PostMapping("/orders/{code}/requery")
    public ResponseEntity<ApiResponse<PaymentOrderResponse>> requery(@PathVariable String code) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.requery(code), "PAYMENT_ORDER_REQUERY_SUCCESS"));
    }

    @Operation(summary = "Reconciliation", description = "SUCCESS orders vs subscriptions, usages vs publications / featured periods / call billings")
    @GetMapping("/reconciliation")
    public ResponseEntity<ApiResponse<PaymentReconciliationResponse>> reconciliation() {
        return ResponseEntity.ok(ApiResponse.success(paymentService.reconciliation(), "PAYMENT_RECONCILIATION_SUCCESS"));
    }

    @PostMapping("/call-billings/search")
    public ResponseEntity<ApiResponse<PageResponse<InterviewCallBilling>>> searchBillings(
            @RequestBody(required = false) CallBillingFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.searchBillings(request), "CALL_BILLING_LIST_SUCCESS"));
    }

    @Operation(summary = "Settle interview minutes manually", description = "Uses current call duration when VideoSDK sync keeps failing")
    @PostMapping("/call-billings/{interviewId}/settle")
    public ResponseEntity<ApiResponse<InterviewCallBilling>> settle(@PathVariable Long interviewId) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.settle(interviewId), "CALL_BILLING_SETTLE_SUCCESS"));
    }

    @Operation(summary = "Statistics", description = "Sandbox revenue by day / plan, companies per plan, quota usage")
    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<PaymentStatsResponse>> stats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.stats(from, to), "PAYMENT_STATS_SUCCESS"));
    }
}
