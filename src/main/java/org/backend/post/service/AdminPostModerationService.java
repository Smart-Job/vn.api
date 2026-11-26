package org.backend.post.service;

import jakarta.persistence.criteria.Predicate;
import org.backend.audit.AdminAuditService;
import org.backend.common.cache.CacheConfig;
import org.backend.common.dto.BaseFilter;
import org.backend.common.exception.*;
import org.backend.common.response.PageResponse;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.post.dto.request.admin.*;
import org.backend.post.dto.response.PostModerationResponse;
import org.backend.post.entity.*;
import org.backend.post.enums.*;
import org.backend.post.permissions.PostPermission;
import org.backend.post.repository.*;
import org.backend.role.service.AdminAccessPolicy;
import org.backend.user.entity.User;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.*;

@Service
public class AdminPostModerationService {
    private final EmployerPostRepository posts;
    private final PostModerationEventRepository events;
    private final PostPublicationPolicy publication;
    private final PostModerationHistory history;
    private final PostAdditionalContentReader content;
    private final AdminAccessPolicy access;
    private final AdminAuditService audit;

    public AdminPostModerationService(
            EmployerPostRepository posts,
            PostModerationEventRepository events,
            PostPublicationPolicy publication,
            PostModerationHistory history,
            PostAdditionalContentReader content,
            AdminAccessPolicy access,
            AdminAuditService audit) {
        this.posts = posts;
        this.events = events;
        this.publication = publication;
        this.history = history;
        this.content = content;
        this.access = access;
        this.audit = audit;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<PostModerationResponse> queue(
            PostModerationStatus status, Long companyId, String keyword,
            Instant createdFrom, Instant createdTo, Pageable pageable) {
        BaseFilter.validateRange(createdFrom, createdTo, "createdFrom/createdTo");
        access.requireAdmin(PostPermission.POST_ADMIN_READ);

        Specification<EmployerPost> filters = AdminPostReadService.status(status).and((root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (companyId != null) {
                predicates.add(criteriaBuilder.equal(root.get("company").get("id"), companyId));
            }
            if (createdFrom != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("createdAt"), createdFrom));
            }
            if (createdTo != null) {
                predicates.add(criteriaBuilder.lessThan(root.get("createdAt"), createdTo));
            }
            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT)
                        .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                predicates.add(criteriaBuilder.like(criteriaBuilder.lower(root.get("title")), pattern, '\\'));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        });
        Sort oldestFirst = Sort.by("createdAt").ascending().and(Sort.by("id"));
        Pageable sortedPage = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), oldestFirst);
        Page<EmployerPost> page = posts.findAll(filters, sortedPage);
        List<Long> postIds = page.getContent().stream().map(EmployerPost::getId).toList();
        Map<Long, PostAdditionalContentReader.Content> contentByPostId = content.readAll(postIds);
        return PageResponse.from(page.map(post ->
                PostModerationResponse.from(post, contentByPostId.get(post.getId()).state())));
    }

    public PageResponse<PostModerationResponse> queue(
            PostModerationStatus status, Long companyId, String keyword, Pageable pageable) {
        return queue(status, companyId, keyword, null, null, pageable);
    }

    @Transactional(readOnly = true)
    public PageResponse<PostModerationEvent> histories(
            Long id, Instant occurredFrom, Instant occurredTo, Pageable pageable) {
        BaseFilter.validateRange(occurredFrom, occurredTo, "occurredFrom/occurredTo");
        access.requireAdmin(PostPermission.POST_ADMIN_READ);
        if (!posts.existsById(id)) {
            throw new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND);
        }
        if (occurredFrom == null && occurredTo == null) {
            return PageResponse.from(events.findByPostIdOrderByOccurredAtDescIdDesc(id, pageable));
        }

        Specification<PostModerationEvent> filters = (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(criteriaBuilder.equal(root.get("postId"), id));
            if (occurredFrom != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("occurredAt"), occurredFrom));
            }
            if (occurredTo != null) {
                predicates.add(criteriaBuilder.lessThan(root.get("occurredAt"), occurredTo));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
        Sort newestFirst = Sort.by(Sort.Direction.DESC, "occurredAt", "id");
        Pageable sortedPage = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), newestFirst);
        return PageResponse.from(events.findAll(filters, sortedPage));
    }

    public PageResponse<PostModerationEvent> histories(Long id, Pageable pageable) {
        return histories(id, null, null, pageable);
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_POST_SEARCH, CacheConfig.PUBLIC_POST_DETAIL}, allEntries = true)
    public PostModerationResponse approve(Long id, PostReviewRequest request) {
        return decide(id, request, null, PostModerationStatus.APPROVED);
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_POST_SEARCH, CacheConfig.PUBLIC_POST_DETAIL}, allEntries = true)
    public PostModerationResponse reject(Long id, PostRejectRequest request) {
        return decide(id, request, normalizeRequiredReason(request.getReason()), PostModerationStatus.REJECTED);
    }

    private PostModerationResponse decide(
            Long postId, PostReviewRequest request, String reason, PostModerationStatus target) {
        User actor = access.beginMutation(PostPermission.POST_ADMIN_REVIEW);
        EmployerPost post = publication.lockPost(postId);
        PostAdditionalContentReader.Content before = content.read(postId);
        PostPublicationPolicy.requireVersion(before.state(), request.getExpectedVersion());

        PostModerationStatus previous = before.state().moderationStatus();
        boolean reconsideringRejection = previous == PostModerationStatus.REJECTED
                && target == PostModerationStatus.APPROVED;
        boolean canReview = previous == PostModerationStatus.PENDING || reconsideringRejection;
        if (!canReview || !Objects.equals(request.getExpectedContentRevision(), before.state().contentRevision())) {
            throw new ConflictException(ErrorMessage.POST_MODIFIED);
        }

        String note = request.getNote();
        if (reconsideringRejection && !StringUtils.hasText(note)) {
            throw new BadRequestException("A note is required to reconsider a rejection");
        }
        if (!post.isOpenForApplications(Instant.now())) {
            throw new ConflictException(ErrorMessage.POST_MODIFIED);
        }
        if (target == PostModerationStatus.APPROVED) {
            if (post.getCompany().getVerificationStatus() != CompanyVerificationStatus.VERIFIED) {
                throw new ConflictException(ErrorMessage.EMPLOYER_POST_COMPANY_NOT_VERIFIED);
            }
            PostPublicationPolicy.requireReviewable(post);
        }
        if (note != null && note.length() > 500) {
            throw new BadRequestException("Note exceeds 500 characters");
        }

        String recordedReason = reason == null ? note : reason;
        history.record(post, actor, target.name(), target, before, recordedReason, note);
        PostAdditionalContentReader.Content after = content.read(postId);
        Map<String, Object> afterSnapshot = auditSnapshot(after);
        if (note != null) {
            afterSnapshot.put("note", note);
        }
        audit.record(actor, "POST_" + target.name(), "POST", postId, auditSnapshot(before), afterSnapshot);
        return PostModerationResponse.from(post, after.state());
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_POST_SEARCH, CacheConfig.PUBLIC_POST_DETAIL}, allEntries = true)
    public PostModerationResponse hide(Long id, PostModerateRequest request) {
        return moderate(id, request, false);
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_POST_SEARCH, CacheConfig.PUBLIC_POST_DETAIL}, allEntries = true)
    public PostModerationResponse restore(Long id, PostModerateRequest request) {
        return moderate(id, request, true);
    }

    private PostModerationResponse moderate(Long postId, PostModerateRequest request, boolean restore) {
        User actor = access.beginMutation(PostPermission.POST_ADMIN_MODERATE);
        EmployerPost post = publication.lockPost(postId);
        PostAdditionalContentReader.Content before = content.read(postId);
        PostPublicationPolicy.requireVersion(before.state(), request.getExpectedVersion());

        boolean publicationHeld = before.state().publicationHeld();
        if (restore != publicationHeld) {
            throw new ConflictException(ErrorMessage.POST_MODIFIED);
        }
        if (restore && before.state().moderationStatus() != PostModerationStatus.HIDDEN) {
            access.requireAdmin(PostPermission.POST_ADMIN_REVIEW);
        }

        PostModerationStatus target = restore ? PostModerationStatus.NOT_SUBMITTED : PostModerationStatus.HIDDEN;
        String action = restore ? "RESTORE" : "HIDE";
        history.record(post, actor, action, target, before, normalizeRequiredReason(request.getReason()));
        PostAdditionalContentReader.Content after = content.read(postId);
        audit.record(actor, "POST_" + action, "POST", postId, auditSnapshot(before), auditSnapshot(after));
        return PostModerationResponse.from(post, after.state());
    }

    private String normalizeRequiredReason(String reason) {
        if (!StringUtils.hasText(reason) || reason.length() > 500) {
            throw new BadRequestException("A reason of 1 to 500 characters is required");
        }
        return reason.trim();
    }

    private Map<String, Object> auditSnapshot(PostAdditionalContentReader.Content content) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("version", content.state().version());
        snapshot.put("contentRevision", content.state().contentRevision());
        snapshot.put("moderationStatus", content.state().moderationStatus());
        snapshot.put("reason", content.state().moderationReason());
        snapshot.put("publicationHeld", content.state().publicationHeld());
        return snapshot;
    }
}
