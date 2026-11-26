package org.backend.post.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.backend.common.exception.*;
import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.company.repository.CompanyRepository;
import org.backend.post.dto.response.AdminPostReviewFields;
import org.backend.post.entity.*;
import org.backend.post.enums.*;
import org.backend.post.repository.EmployerPostRepository;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.util.StringUtils;

import java.time.Instant;

/** Existing business data stays authoritative; only explicit Admin holds restrict publication. */
@Service
public class PostPublicationPolicy {
    private final EmployerPostRepository posts;
    private final CompanyRepository companies;
    private final EntityManager entities;
    private final JdbcTemplate jdbc;

    public PostPublicationPolicy(
            EmployerPostRepository posts,
            CompanyRepository companies,
            EntityManager entities,
            JdbcTemplate jdbc) {
        this.posts = posts;
        this.companies = companies;
        this.entities = entities;
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public EmployerPost lockPost(Long id) {
        Long companyId = posts.findCompanyId(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND));
        Company company = companies.findForUpdate(companyId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND));
        entities.refresh(company);

        jdbc.queryForObject("SELECT id FROM employer_posts WHERE id=? AND NOT is_deleted FOR UPDATE", Long.class, id);
        EmployerPost post = posts.findForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND));
        entities.refresh(post);

        // Refreshing the post also reloads its embedded salary.
        if (post.getLocation() != null) {
            entities.refresh(post.getLocation(), LockModeType.PESSIMISTIC_WRITE);
        }
        entities.refresh(post);
        return post;
    }

    public static void requireVersion(AdminPostReviewFields state, Long expectedVersion) {
        if (expectedVersion == null || expectedVersion < 0) {
            throw new BadRequestException("expectedVersion is required");
        }
        if (expectedVersion != state.version()) {
            throw new ConflictException(ErrorMessage.POST_MODIFIED);
        }
    }

    public static void requireReviewable(EmployerPost post) {
        EmployerPostSalary salary = post.getSalary();
        if (!StringUtils.hasText(post.getTitle()) || !StringUtils.hasText(post.getDescription())
                || post.getPositions() == null || post.getPositions() <= 0
                || salary == null || salary.getSalaryMode() == null) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_MISSING_REQUIRED_INFORMATION);
        }

        boolean invalidFixedSalary = salary.getSalaryMode() == SalaryMode.FIXED
                && (salary.getAmount() == null || salary.getAmount() <= 0);
        boolean invalidSalaryRange = salary.getSalaryMode() == SalaryMode.RANGE
                && (salary.getMin() == null || salary.getMax() == null
                    || salary.getMin() <= 0 || salary.getMax() < salary.getMin());
        if (invalidFixedSalary || invalidSalaryRange) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_SALARY_INVALID);
        }
    }

    public static Specification<EmployerPost> allowedSpecification() {
        return (post, query, criteriaBuilder) -> {
            var holdQuery = query.subquery(Long.class);
            var holdEvent = holdQuery.from(PostModerationEvent.class);
            var laterEventQuery = holdQuery.subquery(Long.class);
            var laterEvent = laterEventQuery.from(PostModerationEvent.class);

            laterEventQuery.select(laterEvent.get("id")).where(
                    criteriaBuilder.equal(laterEvent.get("postId"), holdEvent.get("postId")),
                    criteriaBuilder.greaterThan(laterEvent.get("id"), holdEvent.get("id")));
            // A hold only applies while it is still the latest moderation decision.
            holdQuery.select(holdEvent.get("postId")).where(
                    criteriaBuilder.equal(holdEvent.get("postId"), post.get("id")),
                    holdEvent.get("newStatus").in(PostModerationStatus.HIDDEN, PostModerationStatus.REJECTED),
                    criteriaBuilder.not(criteriaBuilder.exists(laterEventQuery)));

            return criteriaBuilder.and(
                    criteriaBuilder.equal(
                            post.get("company").get("verificationStatus"), CompanyVerificationStatus.VERIFIED),
                    criteriaBuilder.not(criteriaBuilder.exists(holdQuery)));
        };
    }

    public static Specification<EmployerPost> openSpecification(Instant now) {
        return allowedSpecification().and((post, query, criteriaBuilder) -> criteriaBuilder.and(
                criteriaBuilder.equal(post.get("status"), PostStatus.ACTIVE),
                criteriaBuilder.or(
                        criteriaBuilder.isNull(post.get("activeDate")),
                        criteriaBuilder.lessThanOrEqualTo(post.get("activeDate"), now)),
                criteriaBuilder.or(
                        criteriaBuilder.isNull(post.get("expireDate")),
                        criteriaBuilder.greaterThan(post.get("expireDate"), now))));
    }

    public boolean isAllowed(Long id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM employer_posts p JOIN companies c ON c.id=p.company_id
              LEFT JOIN LATERAL(SELECT new_status FROM post_moderation_reviews WHERE post_id=p.id ORDER BY id DESC LIMIT 1)e ON TRUE
              WHERE p.id=? AND NOT p.is_deleted AND NOT c.is_deleted AND c.verification_status='VERIFIED'
                AND COALESCE(e.new_status NOT IN ('HIDDEN','REJECTED'),TRUE))
            """, Boolean.class, id));
    }

    /**
     * Existing callers use this publication check for company verification and moderation holds.
     * Content revision comparison is separate and is handled by the review projection.
     */
    public boolean isContentCurrent(EmployerPost post) {
        return isAllowed(post.getId());
    }
}
