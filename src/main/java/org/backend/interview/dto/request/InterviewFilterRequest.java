package org.backend.interview.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.backend.common.dto.BaseFilter;
import org.backend.common.specification.Condition;
import org.backend.common.specification.Operator;
import org.backend.common.specification.SpecificationUtil;
import org.backend.common.specification.Where;
import org.backend.interview.entity.Interview;
import org.backend.interview.enums.InterviewStatus;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.List;

@Getter
@Setter
public class InterviewFilterRequest extends BaseFilter<Interview> {
    private static final String SCHEDULED_AT = "scheduledAt";

    private List<InterviewStatus> statuses;

    /** NTD: buổi chờ xử lý — đang chờ chọn giờ đề xuất, hoặc đang mở mà đã quá giờ kết thúc. */
    private Boolean needsAction;

    /** Ứng viên: buổi đang mở chưa kết thúc, sắp xếp gần nhất trước. */
    private Boolean upcoming;

    private Long postId;

    private Long applicationId;

    private Instant from;

    private Instant to;

    @Size(max = 150, message = "INTERVIEW_VALID_KEYWORD_MAX_150")
    private String keyword;

    @JsonIgnore
    private Long employerId;

    @JsonIgnore
    private Long candidateId;

    @JsonIgnore
    private Instant now = Instant.now();

    @Override
    public Specification<Interview> toSpecification() {
        Condition condition = new Condition()
                .append(new Where("employer.id", employerId))
                .append(new Where("candidate.id", candidateId))
                .append(new Where("application.id", applicationId))
                .append(new Where("application.post.id", postId))
                .append(new Where("status", Operator.IN, statuses))
                .append(new Where(SCHEDULED_AT, Operator.GREATER_THAN_OR_EQUAL, from))
                .append(new Where(SCHEDULED_AT, Operator.LESS_THAN_OR_EQUAL, to));
        Specification<Interview> specification = SpecificationUtil.<Interview>bySearchQuery(condition)
                .and(SpecificationUtil.likeIgnoreCase(keyword,
                        "application.fullName", "application.email", "application.post.title"));
        if (Boolean.TRUE.equals(needsAction)) specification = specification.and(needsAction(now));
        if (Boolean.TRUE.equals(upcoming)) {
            specification = specification.and((root, query, cb) -> cb.and(
                    root.get("status").in(InterviewStatus.OPEN), cb.greaterThan(root.get("endsAt"), now)));
        }
        return specification;
    }

    @Override
    protected Sort sort() {
        return Boolean.TRUE.equals(upcoming)
                ? Sort.by(Sort.Direction.ASC, SCHEDULED_AT, ID)
                : Sort.by(Sort.Direction.DESC, SCHEDULED_AT, ID);
    }

    public static Specification<Interview> needsAction(Instant now) {
        return (root, query, cb) -> {
            Predicate requested = cb.equal(root.get("status"), InterviewStatus.RESCHEDULE_REQUESTED);
            Predicate overdue = cb.and(root.get("status").in(InterviewStatus.OPEN), cb.lessThan(root.get("endsAt"), now));
            return cb.or(requested, overdue);
        };
    }
}
