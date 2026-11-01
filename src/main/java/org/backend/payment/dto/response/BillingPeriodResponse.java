package org.backend.payment.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.payment.entity.BillingPeriod;

import java.time.Instant;

/** Kỳ mua (số tháng + % giảm giá) cho admin. */
@Getter
@Builder
public class BillingPeriodResponse {
    private Long id;
    private Integer months;
    private Integer discountPercent;
    private boolean active;
    private Instant createdAt;
    private Instant lastModifiedAt;

    public static BillingPeriodResponse from(BillingPeriod period) {
        return BillingPeriodResponse.builder().id(period.getId()).months(period.getMonths())
                .discountPercent(period.getDiscountPercent()).active(period.isActive())
                .createdAt(period.getCreatedAt()).lastModifiedAt(period.getLastModifiedAt()).build();
    }
}
