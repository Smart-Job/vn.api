package org.backend.payment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.payment.dto.response.PaymentOrderResponse;
import org.backend.payment.service.PaymentOrderService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Trang thanh toán giả lập gọi vào đây. Chỉ tồn tại khi {@code app.payment.mock.enabled=true} (mặc định tắt). */
@RestController
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.payment.mock.enabled", havingValue = "true")
@RequestMapping("/api/v1/employer/payments/mock")
@PreAuthorize("hasRole('EMPLOYER')")
@Tag(name = "[Employer] [Payment] Mock gateway", description = "Isolated environments only")
public class MockPaymentController {
    private final PaymentOrderService orderService;

    @Operation(summary = "Complete mock payment", description = "success=true activates the plan through the normal result processor")
    @PostMapping("/{code}/complete")
    public ResponseEntity<ApiResponse<PaymentOrderResponse>> complete(@PathVariable String code,
                                                                      @RequestParam(defaultValue = "true") boolean success) {
        return ResponseEntity.ok(ApiResponse.success(orderService.completeMock(code, success), "PAYMENT_MOCK_COMPLETE_SUCCESS"));
    }
}
