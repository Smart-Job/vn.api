package org.backend.payment.gateway;

import org.backend.payment.enums.GatewayResultType;

/**
 * Kết quả thanh toán đã chuẩn hoá, dùng chung cho IPN, QueryDR và MOCK.
 *
 * @param amountVnd số tiền cổng báo (đã chia 100 với VNPay); null khi cổng không trả
 */
public record GatewayPaymentResult(
        String orderCode,
        String merchantCode,
        GatewayResultType type,
        Long amountVnd,
        String gatewayTxnNo,
        String bankCode,
        String cardType,
        String responseCode,
        String transactionStatus,
        String payDate,
        String message) {

    public static GatewayPaymentResult of(String orderCode, GatewayResultType type, String message) {
        return new GatewayPaymentResult(orderCode, null, type, null, null, null, null, null, null, null, message);
    }
}
