package org.backend.payment.gateway.vnpay;

import org.backend.payment.enums.GatewayResultType;

import java.util.Set;

/**
 * Bảng 2.1a của plan v2: quyết định theo {@code vnp_TransactionStatus}, áp dòng đầu tiên khớp từ trên xuống.
 * Dùng chung cho IPN và QueryDR (sau khi {@code vnp_ResponseCode} của truy vấn = 00).
 */
public final class VnPayResultInterpreter {
    private static final Set<String> DEFINITIVE_FAILURES =
            Set.of("09", "10", "11", "12", "13", "24", "51", "65", "75", "79", "99");

    private VnPayResultInterpreter() {
    }

    public static GatewayResultType interpret(String transactionStatus, String responseCode) {
        if ("00".equals(transactionStatus)) {
            return "00".equals(responseCode) ? GatewayResultType.SUCCESS : GatewayResultType.REVIEW_REQUIRED;
        }
        if ("07".equals(responseCode)) return GatewayResultType.REVIEW_REQUIRED;
        if ("02".equals(transactionStatus) && DEFINITIVE_FAILURES.contains(responseCode)) return GatewayResultType.FAILED;
        if ("01".equals(transactionStatus)) return GatewayResultType.PENDING;
        return GatewayResultType.REVIEW_REQUIRED;
    }

    /**
     * Kết quả QueryDR: {@code vnp_ResponseCode} là mã của chính lời gọi truy vấn (91 = không thấy giao dịch, 94 = gọi
     * trùng/quá dày, còn lại khác 00 là lỗi truy vấn); kết quả thanh toán nằm ở {@code vnp_TransactionStatus}.
     */
    public static GatewayResultType interpretQuery(String queryResponseCode, String transactionStatus) {
        if ("91".equals(queryResponseCode)) return GatewayResultType.NOT_FOUND;
        if (!"00".equals(queryResponseCode)) return GatewayResultType.QUERY_ERROR;
        return switch (transactionStatus == null ? "" : transactionStatus) {
            case "00" -> GatewayResultType.SUCCESS;
            case "01" -> GatewayResultType.PENDING;
            case "02" -> GatewayResultType.FAILED;
            default -> GatewayResultType.REVIEW_REQUIRED;
        };
    }
}
