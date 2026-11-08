package org.backend.resume.repository;

import jakarta.persistence.LockModeType;
import org.backend.resume.entity.Resume;
import org.backend.resume.enums.ResumeSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.time.Instant;

public interface ResumeRepository extends JpaRepository<Resume, Long> {
    @EntityGraph(attributePaths = {"templateRevision", "templateRevision.template"})
    Optional<Resume> findByIdAndUser_Id(Long id, Long userId);

    @Query("""
            SELECT r FROM Resume r
            LEFT JOIN r.templateRevision revision
            LEFT JOIN revision.template template
            WHERE r.user.id = :userId
              AND (:keyword IS NULL OR LOWER(r.title) LIKE CONCAT('%', CAST(:keyword AS String), '%'))
              AND (:primary IS NULL OR r.primary = :primary)
              AND (:templateCode IS NULL OR (r.resumeSource = org.backend.resume.enums.ResumeSource.BUILDER
                   AND template.code = :templateCode))
              AND (:resumeSource IS NULL OR r.resumeSource = :resumeSource)
              AND (:createdFrom IS NULL OR r.createdAt >= :createdFrom)
              AND (:createdTo IS NULL OR r.createdAt < :createdTo)
            """)
    Page<Resume> searchOwned(@Param("userId") Long userId,
                             @Param("keyword") String keyword,
                             @Param("primary") Boolean primary,
                             @Param("templateCode") String templateCode,
                             @Param("resumeSource") ResumeSource resumeSource,
                             @Param("createdFrom") Instant createdFrom,
                             @Param("createdTo") Instant createdTo,
                             Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Resume r WHERE r.id = :id AND r.user.id = :userId")
    Optional<Resume> findOwnedForUpdate(@Param("id") Long id, @Param("userId") Long userId);
    long countByUser_Id(Long userId);
    @EntityGraph(attributePaths = {"templateRevision", "templateRevision.template"})
    List<Resume> findByUser_IdOrderByLastModifiedAtDesc(Long userId);
    Optional<Resume> findByUser_IdAndPrimaryTrue(Long userId);
}
