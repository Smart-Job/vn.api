package org.backend.payment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import org.backend.payment.entity.PaymentOrder;
import org.backend.payment.enums.PaymentOrderStatus;
import org.springframework.data.jpa.domain.Specification;

@Getter @Setter
public class AdminPaymentOrderFilterRequest extends PaymentOrderFilterRequest {
    @Schema(description = "Current dashboard queue: REVIEW_REQUIRED, or a successful plan payment missing its subscription.")
    private Boolean needsAttention;

    public static Specification<PaymentOrder> attentionQueue() {
        return (order, query, cb) -> cb.or(
                cb.equal(order.get("status"), PaymentOrderStatus.REVIEW_REQUIRED),
                cb.and(cb.equal(order.get("status"), PaymentOrderStatus.SUCCESS),
                        cb.isNotNull(order.get("planId")), cb.isNull(order.get("subscriptionId"))));
    }

    @Override
    public Specification<PaymentOrder> toSpecification() {
        var filters = super.toSpecification();
        return Boolean.TRUE.equals(needsAttention) ? filters.and(attentionQueue()) : filters;
    }
}
