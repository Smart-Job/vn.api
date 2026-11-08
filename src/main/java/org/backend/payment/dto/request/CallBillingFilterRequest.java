package org.backend.payment.dto.request;

import jakarta.persistence.criteria.Predicate;
import lombok.Getter;
import lombok.Setter;
import org.backend.common.dto.BaseFilter;
import org.backend.payment.entity.InterviewCallBilling;
import org.backend.payment.enums.CallBillingStatus;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class CallBillingFilterRequest extends BaseFilter<InterviewCallBilling> {
    private CallBillingStatus status;
    private Long companyId;
    /** Chỉ buổi gọi lố quá số phút còn lại. */
    private Boolean shortfallOnly;

    @Override
    public Specification<InterviewCallBilling> toSpecification() {
        Specification<InterviewCallBilling> created = createdAtSpecification();
        return created.and((root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) predicates.add(cb.equal(root.get("status"), status));
            if (companyId != null) predicates.add(cb.equal(root.get("companyId"), companyId));
            if (Boolean.TRUE.equals(shortfallOnly)) predicates.add(cb.greaterThan(root.get("shortfallMinutes"), 0));
            return cb.and(predicates.toArray(Predicate[]::new));
        });
    }
}
