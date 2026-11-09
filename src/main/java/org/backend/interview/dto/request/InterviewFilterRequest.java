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
import org.backend.interview.entity.InterviewRescheduleRequest;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.enums.RescheduleRequestStatus;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.List;

@Getter
@Setter
public class InterviewFilterRequest extends BaseFilter<Interview> {
    private static final String SCHEDULED_AT = "scheduledAt";

    private List<InterviewStatus> statuses;

    /** NTD: buổi chờ xử lý; ứng viên: lịch SCHEDULED chưa xác nhận và chưa có đề xuất dời lịch. */
    private Boolean needsAction;

    /** Buổi đang mở chưa kết thúc, sắp xếp gần nhất trước cho cả hai vai trò. */
    private Boolean upcoming;

    private Long postId;

    private Integer recruitmentRound;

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
        if (from != null && to != null && from.isAfter(to))
            throw new org.backend.common.exception.BadRequestException("from/to must have from before or equal to to");
        Condition condition = new Condition()
                .append(new Where("employer.id", employerId))
                .append(new Where("candidate.id", candidateId))
                .append(new Where("application.id", applicationId))
                .append(new Where("application.post.id", postId))
                .append(new Where("application.recruitmentRound", recruitmentRound))
                .append(new Where("status", Operator.IN, statuses))
                .append(new Where(SCHEDULED_AT, Operator.GREATER_THAN_OR_EQUAL, from))
                .append(new Where(SCHEDULED_AT, Operator.LESS_THAN_OR_EQUAL, to));
        Specification<Interview> keywordFilter = candidateId != null
                ? SpecificationUtil.likeIgnoreCase(keyword,
                        "application.post.title", "application.post.company.name")
                : SpecificationUtil.likeIgnoreCase(keyword,
                        "application.fullName", "application.email", "application.post.title");
        Specification<Interview> specification = SpecificationUtil.<Interview>bySearchQuery(condition)
                .and(createdAtSpecification())
                .and(keywordFilter);
        if (Boolean.TRUE.equals(needsAction)) {
            specification = specification.and(candidateId != null ? candidateNeedsAction(now) : needsAction(now));
        }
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

    public static Specification<Interview> candidateNeedsAction(Instant now) {
        return (root, query, cb) -> {
            var pendingQuery = query.subquery(Long.class);
            var pending = pendingQuery.from(InterviewRescheduleRequest.class);
            pendingQuery.select(pending.get("id")).where(
                    cb.equal(pending.get("interview").get("id"), root.get("id")),
                    cb.equal(pending.get("status"), RescheduleRequestStatus.PENDING));
            return cb.and(cb.equal(root.get("status"), InterviewStatus.SCHEDULED),
                    cb.isNull(root.get("confirmedAt")), cb.greaterThan(root.get("endsAt"), now),
                    cb.not(cb.exists(pendingQuery)));
        };
    }
}
