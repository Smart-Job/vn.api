package org.backend.post.service;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.backend.common.exception.*;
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
@Service @RequiredArgsConstructor
public class PostPublicationPolicy {
    private final EmployerPostRepository posts;
    private final CompanyRepository companies;
    private final EntityManager entities;
    private final JdbcTemplate jdbc;

    @Transactional(propagation=Propagation.MANDATORY)
    public EmployerPost lockPost(Long id) {
        Long companyId=posts.findCompanyId(id).orElseThrow(()->new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND));
        var company=companies.findForUpdate(companyId).orElseThrow(()->new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND));
        entities.refresh(company);
        jdbc.queryForObject("SELECT id FROM employer_posts WHERE id=? AND NOT is_deleted FOR UPDATE",Long.class,id);
        var post=posts.findForUpdate(id).orElseThrow(()->new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND));
        entities.refresh(post);
        // Salary is @Embedded in EmployerPost, so refreshing the locked post already reloads it.
        // EntityManager.refresh only accepts entities; refreshing salary throws IllegalArgumentException.
        if(post.getLocation()!=null)entities.refresh(post.getLocation(),jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        entities.refresh(post);
        return post;
    }
    public static void requireVersion(AdminPostReviewFields state,Long expected) {
        if(expected==null||expected<0)throw new BadRequestException("expectedVersion is required");
        if(expected!=state.version())throw new ConflictException(ErrorMessage.POST_MODIFIED);
    }
    public static void requireReviewable(EmployerPost post) {
        var salary=post.getSalary();
        if(!StringUtils.hasText(post.getTitle())||!StringUtils.hasText(post.getDescription())||post.getPositions()==null||post.getPositions()<=0||salary==null||salary.getSalaryMode()==null)
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_MISSING_REQUIRED_INFORMATION);
        if(salary.getSalaryMode()==SalaryMode.FIXED&&(salary.getAmount()==null||salary.getAmount()<=0)
           ||salary.getSalaryMode()==SalaryMode.RANGE&&(salary.getMin()==null||salary.getMax()==null||salary.getMin()<=0||salary.getMax()<salary.getMin()))
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_SALARY_INVALID);
    }
    public static Specification<EmployerPost> allowedSpecification() {
        return (root,query,cb)->{
            var held=query.subquery(Long.class);var event=held.from(PostModerationEvent.class);
            var later=held.subquery(Long.class);var next=later.from(PostModerationEvent.class);
            later.select(next.get("id")).where(cb.equal(next.get("postId"),event.get("postId")),cb.greaterThan(next.get("id"),event.get("id")));
            held.select(event.get("postId")).where(cb.equal(event.get("postId"),root.get("id")),
                event.get("newStatus").in(PostModerationStatus.HIDDEN,PostModerationStatus.REJECTED),cb.not(cb.exists(later)));
            return cb.and(cb.equal(root.get("company").get("verificationStatus"),CompanyVerificationStatus.VERIFIED),cb.not(cb.exists(held)));
        };
    }
    public static Specification<EmployerPost> openSpecification(Instant now) {
        return allowedSpecification().and((root,query,cb)->cb.and(cb.equal(root.get("status"),PostStatus.ACTIVE),
            cb.or(cb.isNull(root.get("activeDate")),cb.lessThanOrEqualTo(root.get("activeDate"),now)),
            cb.or(cb.isNull(root.get("expireDate")),cb.greaterThan(root.get("expireDate"),now))));
    }
    public boolean isAllowed(Long id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM employer_posts p JOIN companies c ON c.id=p.company_id
              LEFT JOIN LATERAL(SELECT new_status FROM post_moderation_reviews WHERE post_id=p.id ORDER BY id DESC LIMIT 1)e ON TRUE
              WHERE p.id=? AND NOT p.is_deleted AND NOT c.is_deleted AND c.verification_status='VERIFIED'
                AND COALESCE(e.new_status NOT IN ('HIDDEN','REJECTED'),TRUE))
            """,Boolean.class,id));
    }
    public boolean isContentCurrent(EmployerPost post){return isAllowed(post.getId());}
}
