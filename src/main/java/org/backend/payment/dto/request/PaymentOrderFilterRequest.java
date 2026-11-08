package org.backend.payment.dto.request;

import jakarta.persistence.criteria.Predicate;
import lombok.Getter;
import lombok.Setter;
import org.backend.common.dto.BaseFilter;
import org.backend.payment.entity.PaymentOrder;
import org.backend.payment.enums.PaymentGatewayType;
import org.backend.payment.enums.PaymentOrderStatus;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class PaymentOrderFilterRequest extends BaseFilter<PaymentOrder> {
    private PaymentOrderStatus status;
    private PaymentGatewayType gateway;
    private String code;
    private Instant from;
    private Instant to;
    /** Admin lọc theo công ty; phía NTD bị ghi đè bằng công ty của họ. */
    private Long companyId;
    /** Admin: chỉ đơn cần rà soát. */
    private Boolean reviewRequired;

    @Override
    public Specification<PaymentOrder> toSpecification() {
        validateRange(from, to, "from/to");
        Specification<PaymentOrder> created = createdAtSpecification();
        return created.and((root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (companyId != null) predicates.add(cb.equal(root.get("companyId"), companyId));
            if (status != null) predicates.add(cb.equal(root.get("status"), status));
            if (gateway != null) predicates.add(cb.equal(root.get("gateway"), gateway));
            if (StringUtils.hasText(code)) predicates.add(cb.equal(root.get("code"), code.trim()));
            if (from != null) predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            if (to != null) predicates.add(cb.lessThan(root.get("createdAt"), to));
            if (Boolean.TRUE.equals(reviewRequired)) predicates.add(cb.isNotNull(root.get("reviewRequiredAt")));
            return cb.and(predicates.toArray(Predicate[]::new));
        });
    }
}
