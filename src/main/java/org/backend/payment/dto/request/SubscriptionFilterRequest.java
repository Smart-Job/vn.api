package org.backend.payment.dto.request;

import jakarta.persistence.criteria.Predicate;
import lombok.Getter;
import lombok.Setter;
import org.backend.common.dto.BaseFilter;
import org.backend.payment.entity.CompanySubscription;
import org.backend.payment.enums.SubscriptionStatus;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class SubscriptionFilterRequest extends BaseFilter<CompanySubscription> {
    private Long companyId;
    private String planCode;
    private SubscriptionStatus status;
    /** Chỉ đăng ký ACTIVE hết hạn trong N ngày tới. */
    private Integer expiringWithinDays;

    @Override
    public Specification<CompanySubscription> toSpecification() {
        Specification<CompanySubscription> created = createdAtSpecification();
        return created.and((root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (companyId != null) predicates.add(cb.equal(root.get("companyId"), companyId));
            if (StringUtils.hasText(planCode)) predicates.add(cb.equal(root.get("planCode"), planCode.trim().toUpperCase()));
            if (status != null) predicates.add(cb.equal(root.get("status"), status));
            if (expiringWithinDays != null && expiringWithinDays >= 0) {
                Instant now = Instant.now();
                predicates.add(cb.equal(root.get("status"), SubscriptionStatus.ACTIVE));
                predicates.add(cb.greaterThan(root.get("endsAt"), now));
                predicates.add(cb.lessThanOrEqualTo(root.get("endsAt"), now.plus(expiringWithinDays, ChronoUnit.DAYS)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        });
    }
}
