package org.backend.post.service;

import org.backend.common.exception.*;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.dto.response.LookupValueResponse;
import org.backend.lookup.service.LookupService;
import org.backend.post.dto.request.admin.AdminPostFilterRequest;
import org.backend.post.dto.response.*;
import org.backend.post.entity.*;
import org.backend.post.enums.PostModerationStatus;
import org.backend.post.permissions.PostPermission;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.post.repository.AdminPostRiskAssessmentRepository;
import org.backend.role.service.AdminAccessPolicy;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.time.Instant;
import java.util.*;

@Service
public class AdminPostReadService {
    private final EmployerPostRepository posts;
    private final LookupService lookups;
    private final PostAdditionalContentReader content;
    private final AdminAccessPolicy access;
    private final AdminPostRiskAssessmentRepository riskAssessments;
    private final ObjectMapper mapper;

    public AdminPostReadService(
            EmployerPostRepository posts,
            LookupService lookups,
            PostAdditionalContentReader content,
            AdminAccessPolicy access,
            AdminPostRiskAssessmentRepository riskAssessments,
            ObjectMapper mapper) {
        this.posts = posts;
        this.lookups = lookups;
        this.content = content;
        this.access = access;
        this.riskAssessments = riskAssessments;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page<AdminPostResponse> searchAdminPosts(AdminPostFilterRequest request) {
        access.requireAdmin(PostPermission.POST_ADMIN_READ);
        AdminPostFilterRequest filter = request == null ? new AdminPostFilterRequest() : request;
        Specification<EmployerPost> filters = filter.toSpecification()
                .and(status(filter.getModerationStatus()))
                .and(held(filter.getPublicationHeld()));
        if (Boolean.TRUE.equals(filter.getVisibleHighRiskOnly())) {
            filters = filters.and(AdminPostRiskSpecification.visibleHighRisk(Instant.now()));
        }

        Page<EmployerPost> page = posts.findAll(filters, filter.toPageable());
        List<Long> postIds = page.getContent().stream().map(EmployerPost::getId).toList();
        Map<Long, PostAdditionalContentReader.Content> details = content.readAll(postIds);
        Map<Long, AdminPostRiskAssessmentResponse> riskByPost = risks(postIds);
        return page.map(post -> response(post, details.get(post.getId()), riskByPost.get(post.getId())));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AdminPostResponse getAdminPost(Long id) {
        access.requireAdmin(PostPermission.POST_ADMIN_READ);
        EmployerPost post = posts.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND));
        return response(post, content.read(id), risks(List.of(id)).get(id));
    }

    public static Specification<EmployerPost> status(PostModerationStatus selected) {
        return (root, query, criteriaBuilder) -> {
            if (selected == null) {
                return criteriaBuilder.conjunction();
            }
            var reviewQuery = query.subquery(Long.class);
            var review = reviewQuery.from(AdminPostReviewProjection.class);
            reviewQuery.select(review.get("id")).where(
                    criteriaBuilder.equal(review.get("id"), root.get("id")),
                    criteriaBuilder.equal(review.get("moderationStatus"), selected));
            return criteriaBuilder.exists(reviewQuery);
        };
    }

    public static Specification<EmployerPost> held(Boolean selected) {
        return (root, query, criteriaBuilder) -> {
            if (selected == null) {
                return criteriaBuilder.conjunction();
            }
            var holdQuery = query.subquery(Long.class);
            var hold = holdQuery.from(AdminPostHoldProjection.class);
            holdQuery.select(hold.get("id")).where(
                    criteriaBuilder.equal(hold.get("id"), root.get("id")),
                    criteriaBuilder.equal(hold.get("publicationHeld"), selected));
            return criteriaBuilder.exists(holdQuery);
        };
    }

    private AdminPostResponse response(EmployerPost post, PostAdditionalContentReader.Content details,
                                       AdminPostRiskAssessmentResponse riskAssessment) {
        if (details == null) {
            throw new ConflictException(ErrorMessage.POST_MODIFIED);
        }
        EmployerPostResponse base = EmployerPostResponse.from(
                post,
                one(LookupTypes.POST_EXPERIENCE_LEVEL, post.getExperienceLevelCode()),
                many(LookupTypes.POST_SKILL, post.getSkillCodes()),
                many(LookupTypes.POST_BENEFIT, post.getBenefitCodes()),
                one(LookupTypes.POST_JOB_POSITION, post.getJobPositionCode()));
        Boolean current = details.state().lastReviewedAt() == null ? null : details.contentCurrent();
        return new AdminPostResponse(base, details.fields(), details.state(), current, riskAssessment);
    }
    private Map<Long, AdminPostRiskAssessmentResponse> risks(List<Long> postIds) {
        if (postIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, AdminPostRiskAssessmentResponse> result = new HashMap<>();
        for (AdminPostRiskAssessment assessment : riskAssessments.findByPostIdIn(postIds)) {
            AdminPostRiskReviewResponse data = null;
            if (assessment.getResultJson() != null) {
                try {
                    data = mapper.readValue(assessment.getResultJson(), AdminPostRiskReviewResponse.class);
                } catch (Exception ignored) {
                    // Keep the post readable if a stored AI result cannot be parsed.
                }
            }
            result.put(assessment.getPostId(), new AdminPostRiskAssessmentResponse(assessment.getStatus(), data));
        }
        return result;
    }
    private LookupValueResponse one(String type, String code) {
        return code == null ? null : many(type, List.of(code)).stream().findFirst().orElse(null);
    }

    private List<LookupValueResponse> many(String type, List<String> codes) {
        return codes == null || codes.isEmpty() ? List.of() : lookups.resolveReferences(type, codes);
    }
}
