package org.backend.application.repository;

import org.backend.application.entity.Application;
import org.backend.application.enums.ApplicationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ApplicationRepository extends JpaRepository<Application, Long>, JpaSpecificationExecutor<Application> {

    interface DailyApplications {
        String getDay(); Long getApplications();
    }

    long countByPost_Id(Long postId);

    @Query("select a.post.company.id from Application a where a.id = :id")
    Optional<Long> findCompanyId(@Param("id") Long id);

    /** Hồ sơ theo ngày giờ Việt Nam (ngày dạng {@code yyyy-MM-dd}) — thống kê hiệu quả tin. */
    @Query(value = """
            SELECT TO_CHAR(created_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYY-MM-DD') AS day, COUNT(*) AS applications
            FROM applications WHERE post_id = :postId AND NOT is_deleted GROUP BY 1 ORDER BY 1
            """, nativeQuery = true)
    List<DailyApplications> countDailyByPost(@Param("postId") Long postId);

    @Query(value = """
            SELECT a.status, COUNT(*)
            FROM applications a
            JOIN employer_posts p ON p.id = a.post_id
            JOIN companies c ON c.id = p.company_id
            WHERE p.employer_id = :employerId
              AND NOT a.is_deleted AND NOT p.is_deleted AND NOT c.is_deleted
              AND (CAST(:postId AS BIGINT) IS NULL OR p.id = :postId)
              AND (CAST(:recruitmentRound AS INTEGER) IS NULL OR a.recruitment_round = :recruitmentRound)
              AND (CAST(:keyword AS TEXT) IS NULL OR
                   LOWER(a.full_name) LIKE :keyword OR LOWER(a.email) LIKE :keyword OR
                   LOWER(a.phone) LIKE :keyword OR LOWER(p.title) LIKE :keyword OR
                   LOWER(c.name) LIKE :keyword)
              AND (CAST(:appliedFrom AS TIMESTAMPTZ) IS NULL OR a.created_at >= :appliedFrom)
              AND (CAST(:appliedTo AS TIMESTAMPTZ) IS NULL OR a.created_at <= :appliedTo)
            GROUP BY a.status
            """, nativeQuery = true)
    List<Object[]> countByStatus(@Param("employerId") Long employerId, @Param("postId") Long postId,
                                 @Param("recruitmentRound") Integer recruitmentRound, @Param("keyword") String keyword,
                                 @Param("appliedFrom") Instant appliedFrom, @Param("appliedTo") Instant appliedTo);

    @Override
    @EntityGraph(attributePaths = {"post", "post.company", "post.employer", "candidate"})
    Page<Application> findAll(Specification<Application> specification, Pageable pageable);

    @EntityGraph(attributePaths = {"post", "post.company", "post.employer", "candidate"})
    Optional<Application> findWithPostById(Long id);

    @EntityGraph(attributePaths = {"post", "post.company"})
    Optional<Application> findByIdAndCandidate_Id(Long id, Long candidateId);

    @EntityGraph(attributePaths = {"post", "post.company", "candidate"})
    Optional<Application> findByIdAndPost_Employer_Id(Long id, Long employerId);

    Optional<Application> findFirstByPost_IdAndCandidate_IdOrderByCreatedAtDesc(Long postId, Long candidateId);

    Optional<Application> findFirstByPost_IdAndRecruitmentRoundAndCandidate_IdOrderByCreatedAtDesc(
            Long postId, Integer recruitmentRound, Long candidateId);

    List<Application> findByPost_IdAndCandidate_IdAndIdNotOrderByCreatedAtDesc(Long postId, Long candidateId, Long id);

    long countByPost_IdAndStatus(Long postId, ApplicationStatus status);

    long countByPost_IdAndRecruitmentRoundAndStatus(Long postId, Integer recruitmentRound, ApplicationStatus status);

    long countByCandidate_Id(Long candidateId);

    long countByPost_Employer_Id(Long employerId);

    long countByPost_Company_Id(Long companyId);

    boolean existsByPost_Id(Long postId);

    @Query("""
            SELECT a.status, COUNT(a) FROM Application a
            WHERE a.candidate.id = :candidateId
            GROUP BY a.status
            """)
    List<Object[]> countByStatusForCandidate(@Param("candidateId") Long candidateId);

    /** Tin ứng viên đang/đã ứng tuyển, trừ đơn đã rút — không gợi ý lại các tin này. */
    @Query("""
            SELECT DISTINCT a.post.id FROM Application a
            WHERE a.candidate.id = :candidateId AND a.status <> :excluded
              AND a.recruitmentRound = a.post.recruitmentRound
            """)
    List<Long> findAppliedPostIds(@Param("candidateId") Long candidateId,
                                  @Param("excluded") ApplicationStatus excluded);

    @Query("""
            SELECT a.status, COUNT(a) FROM Application a
            WHERE a.post.employer.id = :employerId
            GROUP BY a.status
            """)
    List<Object[]> countByStatusForEmployer(@Param("employerId") Long employerId);

    @Query("""
            SELECT a.status, COUNT(a) FROM Application a
            WHERE a.post.company.id = :companyId
            GROUP BY a.status
            """)
    List<Object[]> countByStatusForCompany(@Param("companyId") Long companyId);
}
