package org.backend.post.repository;

import org.backend.post.entity.EmployerPost;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

public interface EmployerPostRepository extends JpaRepository<EmployerPost, Long>, JpaSpecificationExecutor<EmployerPost> {

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"company", "salary", "location", "location.province"})
    @Query("select p from EmployerPost p where p.id = :id")
    java.util.Optional<EmployerPost> findForRiskReviewById(@Param("id") Long id);

    interface PublicationState {
        Instant getPaidUntil(); Instant getFeaturedUntil();
    }

    @Query("select p.company.id from EmployerPost p where p.id = :id")
    java.util.Optional<Long> findCompanyId(@Param("id") Long id);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from EmployerPost p where p.id = :id")
    java.util.Optional<EmployerPost> findForUpdate(@Param("id") Long id);

    long countByEmployer_Id(Long employerId);

    long countByCompany_Id(Long companyId);

    @Query("""
            SELECT p.status, COUNT(p) FROM EmployerPost p
            WHERE p.employer.id = :employerId
            GROUP BY p.status
            """)
    List<Object[]> countByStatusForEmployer(@Param("employerId") Long employerId);

    @Query("""
            SELECT p.status, COUNT(p) FROM EmployerPost p
            WHERE p.company.id = :companyId
            GROUP BY p.status
            """)
    List<Object[]> countByStatusForCompany(@Param("companyId") Long companyId);

    long countByFeaturedUntilAfter(Instant now);

    /** Công ty lên gói cao hơn: tin đang hiển thị được ưu tiên theo gói mới (không bao giờ hạ). */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE employer_posts SET listing_priority = :priority, plan_code = :planCode
            WHERE company_id = :companyId AND paid_until > :now AND listing_priority < :priority AND NOT is_deleted
            """, nativeQuery = true)
    int promoteVisiblePosts(@Param("companyId") Long companyId, @Param("priority") int priority,
                            @Param("planCode") String planCode, @Param("now") Instant now);

    /** Khóa tin và đọc thời hạn hiển thị / nổi bật mới nhất từ DB (không lấy bản trong persistence context). */
    @Query(value = """
            SELECT paid_until AS paidUntil, featured_until AS featuredUntil FROM employer_posts WHERE id = :id FOR UPDATE
            """, nativeQuery = true)
    PublicationState lockPublicationState(@Param("id") Long id);

    /** Bắt đầu lần đăng mới: thời hạn hiển thị + ưu tiên / nhãn theo gói; cho phép gửi lại email sắp hết hạn. */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE employer_posts SET paid_until = :paidUntil, expiring_notified_at = NULL,
                   listing_priority = :priority, plan_code = :planCode
            WHERE id = :id
            """, nativeQuery = true)
    int startPublication(@Param("id") Long id, @Param("paidUntil") Instant paidUntil, @Param("priority") int priority,
                         @Param("planCode") String planCode);

    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE employer_posts SET featured_until = :featuredUntil, featured_ended_notified_at = NULL WHERE id = :id",
            nativeQuery = true)
    int startFeatured(@Param("id") Long id, @Param("featuredUntil") Instant featuredUntil);

    @Query("""
            select p.id from EmployerPost p
            where p.status = org.backend.post.enums.PostStatus.ACTIVE and p.expiringNotifiedAt is null
              and p.paidUntil > :now and p.paidUntil <= :until
            order by p.paidUntil
            """)
    List<Long> findIdsDueExpiringNotice(@Param("now") Instant now, @Param("until") Instant until, Pageable limit);

    @Query("""
            select p.id from EmployerPost p
            where p.featuredUntil is not null and p.featuredEndedNotifiedAt is null
              and p.featuredUntil <= :now and p.featuredUntil > :since
            order by p.featuredUntil
            """)
    List<Long> findIdsDueFeaturedEndedNotice(@Param("now") Instant now, @Param("since") Instant since, Pageable limit);

    /** Giành quyền gửi email; trả 0 nếu job khác đã gửi. */
    @Transactional
    @Modifying
    @Query(value = "UPDATE employer_posts SET expiring_notified_at = :now WHERE id = :id AND expiring_notified_at IS NULL",
            nativeQuery = true)
    int claimExpiringNotice(@Param("id") Long id, @Param("now") Instant now);

    @Transactional
    @Modifying
    @Query(value = "UPDATE employer_posts SET featured_ended_notified_at = :now WHERE id = :id AND featured_ended_notified_at IS NULL",
            nativeQuery = true)
    int claimFeaturedEndedNotice(@Param("id") Long id, @Param("now") Instant now);
}
