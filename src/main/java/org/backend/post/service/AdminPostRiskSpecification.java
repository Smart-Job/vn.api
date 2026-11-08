package org.backend.post.service;

import java.time.Instant;
import org.backend.post.entity.AdminPostRiskAssessment;
import org.backend.post.entity.EmployerPost;
import org.backend.post.enums.AdminPostRiskAssessmentStatus;
import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.springframework.data.jpa.domain.Specification;

public final class AdminPostRiskSpecification {
    private AdminPostRiskSpecification() {}

    public static Specification<EmployerPost> visibleHighRisk(Instant now) {
        return PostPublicationPolicy.openSpecification(now).and((post, query, cb) -> {
            var high = query.subquery(Long.class);
            var assessment = high.from(AdminPostRiskAssessment.class);
            var level = ((HibernateCriteriaBuilder) cb).sql(
                    "(cast(? as jsonb) ->> 'riskLevel')", String.class, assessment.get("resultJson"));
            high.select(assessment.get("postId")).where(
                    cb.equal(assessment.get("postId"), post.get("id")),
                    cb.equal(assessment.get("status"), AdminPostRiskAssessmentStatus.COMPLETED),
                    cb.equal(level, "HIGH"));
            return cb.exists(high);
        });
    }
}
