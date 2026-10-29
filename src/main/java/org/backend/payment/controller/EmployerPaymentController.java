package org.backend.payment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.payment.dto.request.PaymentOrderFilterRequest;
import org.backend.payment.dto.response.PaymentOrderResponse;
import org.backend.payment.service.PaymentOrderService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Đơn thanh toán gói của NTD (tạo đơn ở {@code POST /subscription/orders}). */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/employer")
@PreAuthorize("hasRole('EMPLOYER')")
@Tag(name = "[Employer] [Payment] APIs", description = "Subscription payment orders via VNPay")
public class EmployerPaymentController {
    private final PaymentOrderService orderService;

    @PostMapping("/payments/orders/search")
    public ResponseEntity<ApiResponse<PageResponse<PaymentOrderResponse>>> searchOrders(
            @RequestBody(required = false) PaymentOrderFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(orderService.search(request), "PAYMENT_ORDER_LIST_SUCCESS"));
    }

    @Operation(summary = "Get payment order", description = "Polled by the payment result page")
    @GetMapping("/payments/orders/{code}")
    public ResponseEntity<ApiResponse<PaymentOrderResponse>> getOrder(@PathVariable String code) {
        return ResponseEntity.ok(ApiResponse.success(orderService.get(code), "PAYMENT_ORDER_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Request cancel", description = "Records the request; a payment completed at the gateway still activates the plan")
    @PostMapping("/payments/orders/{code}/cancel")
    public ResponseEntity<ApiResponse<PaymentOrderResponse>> cancelOrder(@PathVariable String code) {
        return ResponseEntity.ok(ApiResponse.success(orderService.cancel(code), "PAYMENT_ORDER_CANCEL_SUCCESS"));
    }
}
