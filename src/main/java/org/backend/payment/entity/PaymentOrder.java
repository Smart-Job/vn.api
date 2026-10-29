package org.backend.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.payment.enums.PaymentCompletionSource;
import org.backend.payment.enums.PaymentGatewayType;
import org.backend.payment.enums.PaymentOrderStatus;
import org.backend.payment.enums.PurchaseType;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;

/**
 * Một lần mua gói VIP qua cổng. Gói, số tháng và các khoản giá là snapshot lúc tạo — không đổi khi admin sửa gói.
 * Trạng thái chỉ đổi qua {@code PaymentResultProcessor} (IPN, QueryDR, MOCK) hoặc job đối soát.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "payment_orders")
public class PaymentOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 32)
    private String code;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "created_by_user_id", nullable = false)
    private Long createdByUserId;

    // Snapshot báo giá lúc tạo đơn mua gói
    @Column(name = "plan_id")
    private Long planId;

    @Column(name = "plan_code", length = 30)
    private String planCode;

    @Column(name = "plan_name", length = 100)
    private String planName;

    private Integer months;

    @Enumerated(EnumType.STRING)
    @Column(name = "purchase_type", length = 20)
    private PurchaseType purchaseType;

    /** Giá niêm yết = giá tháng × số tháng. */
    @Column(name = "list_amount")
    private Long listAmount;

    @Builder.Default
    @Column(name = "discount_amount", nullable = false)
    private Long discountAmount = 0L;

    /** Giá trị còn lại của gói cũ được trừ khi nâng cấp. */
    @Builder.Default
    @Column(name = "credit_amount", nullable = false)
    private Long creditAmount = 0L;

    /** Gói đang chạy lúc báo giá (gia hạn / nâng cấp). */
    @Column(name = "replaces_subscription_id")
    private Long replacesSubscriptionId;

    /** Gói được kích hoạt khi đơn thành công. */
    @Column(name = "subscription_id")
    private Long subscriptionId;

    /** Số phải trả qua cổng = niêm yết − giảm giá − bù trừ. */
    @Column(name = "amount_vnd", nullable = false)
    private Long amountVnd;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentGatewayType gateway;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentOrderStatus status;

    @Column(name = "payment_url", columnDefinition = "TEXT")
    private String paymentUrl;

    /** {@code vnp_CreateDate} lúc tạo URL; QueryDR dùng làm {@code vnp_TransactionDate}. */
    @Column(name = "gateway_create_date", length = 14)
    private String gatewayCreateDate;

    @Column(name = "client_ip", length = 64)
    private String clientIp;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    /** Việc NTD đang làm dở khi bấm "Nâng cấp gói"; chỉ lưu và trả lại cho FE, không tự thực hiện. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "return_context", columnDefinition = "jsonb")
    private Map<String, Object> returnContext;

    @Column(name = "cancel_requested_at")
    private Instant cancelRequestedAt;

    @Column(name = "gateway_txn_no", length = 50)
    private String gatewayTxnNo;

    @Column(name = "bank_code", length = 30)
    private String bankCode;

    @Column(name = "card_type", length = 30)
    private String cardType;

    @Column(name = "response_code", length = 10)
    private String responseCode;

    @Column(name = "transaction_status", length = 10)
    private String transactionStatus;

    @Column(name = "gateway_pay_date", length = 14)
    private String gatewayPayDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "completed_by", length = 20)
    private PaymentCompletionSource completedBy;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "review_required_at")
    private Instant reviewRequiredAt;

    @Column(name = "review_reason", length = 255)
    private String reviewReason;

    @Column(name = "last_queried_at")
    private Instant lastQueriedAt;

    @Builder.Default
    @Column(name = "query_attempts", nullable = false)
    private Integer queryAttempts = 0;

    /** Số lần QueryDR hợp lệ trả 91 sau khi đã quá hạn + grace. */
    @Builder.Default
    @Column(name = "not_found_count", nullable = false)
    private Integer notFoundCount = 0;

    @Column(length = 500)
    private String note;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "last_modified_at", nullable = false)
    private Instant lastModifiedAt;

}
