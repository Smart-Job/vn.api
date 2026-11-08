package org.backend.application.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.backend.application.entity.Application;
import org.backend.application.enums.ApplicationStatus;
import org.backend.common.dto.BaseFilter;
import org.backend.common.specification.Condition;
import org.backend.common.specification.Operator;
import org.backend.common.specification.SpecificationUtil;
import org.backend.common.specification.Where;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.List;

@Getter
@Setter
public class ApplicationFilterRequest extends BaseFilter<Application> {

    private Long postId;

    private Integer recruitmentRound;

    private Long candidateId;

    private Long employerId;

    private Long companyId;

    private List<ApplicationStatus> statuses;

    @Size(max = 150, message = "APPLICATION_VALID_KEYWORD_MAX_150")
    private String keyword;

    private Instant appliedFrom;

    private Instant appliedTo;

    @Override
    public Specification<Application> toSpecification() {
        if (appliedFrom != null && appliedTo != null && appliedFrom.isAfter(appliedTo))
            throw new org.backend.common.exception.BadRequestException("appliedFrom/appliedTo must have from before or equal to to");
        Condition condition = new Condition()
                .append(new Where("post.id", postId))
                .append(new Where("recruitmentRound", recruitmentRound))
                .append(new Where("candidate.id", candidateId))
                .append(new Where("post.employer.id", employerId))
                .append(new Where("post.company.id", companyId))
                .append(new Where("status", Operator.IN, statuses))
                .append(new Where(CREATED_AT, Operator.GREATER_THAN_OR_EQUAL, appliedFrom))
                .append(new Where(CREATED_AT, Operator.LESS_THAN_OR_EQUAL, appliedTo));
        return SpecificationUtil.<Application>bySearchQuery(condition)
                .and(createdAtSpecification())
                .and(SpecificationUtil.likeIgnoreCase(keyword,
                        "fullName", "email", "phone", "post.title", "post.company.name"));
    }
}
