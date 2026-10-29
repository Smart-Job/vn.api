package org.backend.payment.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;
import org.backend.payment.enums.PurchaseType;

import java.time.Instant;

/** Báo giá mua / gia hạn / nâng cấp gói. Gửi lại {@code amount} làm {@code expectedAmount} khi tạo đơn. */
@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SubscriptionQuoteResponse {
    private Long planId;
    private String planCode;
    private String planName;
    private int months;
    private PurchaseType purchaseType;
    private long monthlyPrice;
    private long listAmount;
    private int discountPercent;
    private long discountAmount;
    /** Giá trị còn lại của gói cũ được trừ (chỉ khi nâng cấp). */
    private long creditAmount;
    /** Số phải trả. */
    private long amount;
    private Instant startsAt;
    private Instant endsAt;
    private String currentPlanCode;
    private Long currentSubscriptionId;
    private Instant currentEndsAt;
}
