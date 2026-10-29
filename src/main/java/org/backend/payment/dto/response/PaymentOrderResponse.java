package org.backend.payment.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;
import org.backend.payment.entity.PaymentOrder;
import org.backend.payment.enums.PaymentCompletionSource;
import org.backend.payment.enums.PaymentGatewayType;
import org.backend.payment.enums.PaymentOrderStatus;
import org.backend.payment.enums.PurchaseType;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PaymentOrderResponse {
    private Long id;
    private String code;
    private Long companyId;
    private String companyName;
    private String planCode;
    private String planName;
    private Integer months;
    private PurchaseType purchaseType;
    private Long listAmount;
    private Long discountAmount;
    private Long creditAmount;
    /** Số phải trả qua cổng. */
    private Long amount;
    /** Đăng ký được kích hoạt khi đơn thành công. */
    private Long subscriptionId;
    private PaymentGatewayType gateway;
    private PaymentOrderStatus status;
    /** Chỉ trả khi đơn còn chờ thanh toán và chưa yêu cầu huỷ. */
    private String paymentUrl;
    private Instant expiresAt;
    private Instant cancelRequestedAt;
    private Instant paidAt;
    private Instant finishedAt;
    private String bankCode;
    private String cardType;
    private String responseCode;
    private String transactionStatus;
    private Map<String, Object> returnContext;
    private Instant createdAt;
    // Chỉ cho admin
    private String gatewayTxnNo;
    private PaymentCompletionSource completedBy;
    private Instant reviewRequiredAt;
    private String reviewReason;
    private Integer queryAttempts;
    private Instant lastQueriedAt;
    private String note;
    private List<GatewayLogResponse> gatewayLogs;

    public static PaymentOrderResponse forEmployer(PaymentOrder order, Instant now) {
        boolean payable = order.getStatus() == PaymentOrderStatus.PENDING && order.getCancelRequestedAt() == null
                && order.getExpiresAt().isAfter(now);
        return base(order).paymentUrl(payable ? order.getPaymentUrl() : null).build();
    }

    public static PaymentOrderResponseBuilder forAdmin(PaymentOrder order) {
        return base(order).companyId(order.getCompanyId()).gatewayTxnNo(order.getGatewayTxnNo())
                .completedBy(order.getCompletedBy()).reviewRequiredAt(order.getReviewRequiredAt())
                .reviewReason(order.getReviewReason()).queryAttempts(order.getQueryAttempts())
                .lastQueriedAt(order.getLastQueriedAt()).note(order.getNote());
    }

    private static PaymentOrderResponseBuilder base(PaymentOrder order) {
        return PaymentOrderResponse.builder().id(order.getId()).code(order.getCode())
                .planCode(order.getPlanCode()).planName(order.getPlanName()).months(order.getMonths())
                .purchaseType(order.getPurchaseType()).listAmount(order.getListAmount())
                .discountAmount(order.getDiscountAmount()).creditAmount(order.getCreditAmount())
                .amount(order.getAmountVnd()).subscriptionId(order.getSubscriptionId()).gateway(order.getGateway())
                .status(order.getStatus()).expiresAt(order.getExpiresAt()).cancelRequestedAt(order.getCancelRequestedAt())
                .paidAt(order.getPaidAt()).finishedAt(order.getFinishedAt()).bankCode(order.getBankCode())
                .cardType(order.getCardType()).responseCode(order.getResponseCode())
                .transactionStatus(order.getTransactionStatus()).returnContext(order.getReturnContext())
                .createdAt(order.getCreatedAt());
    }
}
