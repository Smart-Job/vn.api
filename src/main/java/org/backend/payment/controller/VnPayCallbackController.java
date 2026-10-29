package org.backend.payment.controller;

import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.payment.config.PaymentProperties;
import org.backend.payment.config.VnPayProperties;
import org.backend.payment.enums.GatewayLogKind;
import org.backend.payment.enums.PaymentCompletionSource;
import org.backend.payment.enums.PaymentGatewayType;
import org.backend.payment.gateway.GatewayPaymentResult;
import org.backend.payment.gateway.vnpay.VnPayClient;
import org.backend.payment.service.GatewayLogService;
import org.backend.payment.service.PaymentResultProcessor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Callback VNPay. IPN là nguồn xác nhận (cùng QueryDR); Return URL chỉ chuyển NTD về trang kết quả, trừ khi bật
 * {@code app.payment.vnpay.confirm-from-return} (dùng ở local, nơi VNPay không gọi IPN về được).
 * IPN luôn trả đúng JSON {@code {RspCode, Message}} của VNPay, không qua {@code ApiResponse} / exception handler.
 */
@Slf4j
@Hidden
@RestController
@RequiredArgsConstructor
public class VnPayCallbackController {
    private final VnPayClient vnPayClient;
    private final PaymentResultProcessor resultProcessor;
    private final GatewayLogService gatewayLogService;
    private final PaymentProperties properties;
    private final VnPayProperties vnPayProperties;

    @GetMapping("/api/v1/webhooks/vnpay/ipn")
    public ResponseEntity<Map<String, String>> ipn(@RequestParam Map<String, String> params) {
        String orderCode = params.get("vnp_TxnRef");
        Long logId = null;
        try {
            GatewayPaymentResult result = vnPayClient.parseCallback(params);
            logId = gatewayLogService.record(PaymentGatewayType.VNPAY, GatewayLogKind.IPN, orderCode, payload(params),
                    result != null);
            if (result == null) return respond(logId, "97", "Invalid signature");
            PaymentResultProcessor.Outcome outcome = resultProcessor.apply(result, PaymentCompletionSource.IPN,
                    PaymentGatewayType.VNPAY, vnPayClient.expectedTmnCode());
            String[] rsp = rspCode(outcome);
            return respond(logId, rsp[0], rsp[1]);
        } catch (RuntimeException exception) {
            log.error("VNPay IPN processing failed for {}", orderCode, exception);
            return respond(logId, "99", "Unknown error");
        }
    }

    @GetMapping("/api/v1/payments/vnpay/return")
    public ResponseEntity<Void> returnUrl(@RequestParam Map<String, String> params) {
        String orderCode = params.getOrDefault("vnp_TxnRef", "");
        boolean valid = false;
        try {
            GatewayPaymentResult result = vnPayClient.parseCallback(params);
            valid = result != null;
            Long logId = gatewayLogService.record(PaymentGatewayType.VNPAY, GatewayLogKind.RETURN, orderCode, payload(params), valid);
            if (valid && vnPayProperties.isConfirmFromReturn()) {
                // Chỉ khi bật cấu hình (local): kết quả đã ký đi qua đúng bộ xử lý của IPN, idempotent như IPN.
                PaymentResultProcessor.Outcome outcome = resultProcessor.apply(result, PaymentCompletionSource.RETURN,
                        PaymentGatewayType.VNPAY, vnPayClient.expectedTmnCode());
                String[] rsp = rspCode(outcome);
                gatewayLogService.result(logId, rsp[0], "Processed from return URL: " + rsp[1]);
            }
        } catch (RuntimeException exception) {
            log.warn("Cannot process VNPay return for {}", orderCode, exception);
        }
        String target = properties.getResultUrl() + "?code=" + URLEncoder.encode(orderCode, StandardCharsets.UTF_8)
                + (valid ? "" : "&invalid=1");
        HttpHeaders headers = new HttpHeaders();
        headers.setLocation(URI.create(target));
        return new ResponseEntity<>(headers, HttpStatus.FOUND);
    }

    /** Mã {@code RspCode} VNPay tương ứng kết quả xử lý. */
    private static String[] rspCode(PaymentResultProcessor.Outcome outcome) {
        return switch (outcome) {
            case CONFIRMED -> new String[]{"00", "Confirm Success"};
            case ALREADY_CONFIRMED -> new String[]{"02", "Order already confirmed"};
            case ORDER_NOT_FOUND -> new String[]{"01", "Order not found"};
            case INVALID_AMOUNT -> new String[]{"04", "Invalid amount"};
            case INVALID_MERCHANT, IGNORED -> new String[]{"99", "Unknown error"};
        };
    }

    private ResponseEntity<Map<String, String>> respond(Long logId, String code, String message) {
        try {
            gatewayLogService.result(logId, code, message);
        } catch (RuntimeException exception) {
            log.warn("Cannot update gateway log {}", logId, exception);
        }
        Map<String, String> body = new LinkedHashMap<>();
        body.put("RspCode", code);
        body.put("Message", message);
        return ResponseEntity.ok(body);
    }

    /** Lưu nguyên tham số (VNPay không gửi số thẻ đầy đủ), bỏ chữ ký cho gọn. */
    private static String payload(Map<String, String> params) {
        return new TreeMap<>(params).entrySet().stream()
                .filter(entry -> !entry.getKey().startsWith("vnp_SecureHash"))
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(Collectors.joining("&"));
    }
}
