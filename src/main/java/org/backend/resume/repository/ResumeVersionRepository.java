package org.backend.resume.repository;

import org.backend.resume.entity.ResumeVersion;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface ResumeVersionRepository extends JpaRepository<ResumeVersion, Long> {
    Optional<ResumeVersion> findByResume_IdAndVersionNo(Long resumeId, int versionNo);

    @Query("""
            SELECT v FROM ResumeVersion v
            WHERE v.resume.id = :resumeId
              AND (:minVersionNo IS NULL OR v.versionNo >= :minVersionNo)
              AND (:maxVersionNo IS NULL OR v.versionNo <= :maxVersionNo)
              AND (:restored IS NULL
                   OR (:restored = true AND v.restoredFromVersionNo IS NOT NULL)
                   OR (:restored = false AND v.restoredFromVersionNo IS NULL))
            """)
    Page<ResumeVersion> search(@Param("resumeId") Long resumeId,
                               @Param("minVersionNo") Integer minVersionNo,
                               @Param("maxVersionNo") Integer maxVersionNo,
                               @Param("restored") Boolean restored,
                               Pageable pageable);
}
