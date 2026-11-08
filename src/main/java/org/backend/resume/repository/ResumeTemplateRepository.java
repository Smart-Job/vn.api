package org.backend.resume.repository;

import org.backend.resume.entity.ResumeTemplate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.time.Instant;

public interface ResumeTemplateRepository extends JpaRepository<ResumeTemplate, Long> {
    Optional<ResumeTemplate> findByCode(String code);
    Optional<ResumeTemplate> findFirstByActiveTrueAndCurrentRevisionIsNotNullOrderByIdAsc();

    Optional<ResumeTemplate> findByIdAndActiveTrue(Long id);

    @Query("""
            SELECT template FROM ResumeTemplate template
            WHERE (:active IS NULL OR template.active = :active)
              AND (:keyword IS NULL OR LOWER(template.code) LIKE CONCAT('%', CAST(:keyword AS String), '%')
                   OR LOWER(template.name) LIKE CONCAT('%', CAST(:keyword AS String), '%')
                   OR LOWER(template.nameEn) LIKE CONCAT('%', CAST(:keyword AS String), '%'))
              AND (:createdFrom IS NULL OR template.createdAt >= :createdFrom)
              AND (:createdTo IS NULL OR template.createdAt < :createdTo)
            """)
    Page<ResumeTemplate> search(@Param("keyword") String keyword,
                                @Param("active") Boolean active,
                                @Param("createdFrom") Instant createdFrom,
                                @Param("createdTo") Instant createdTo,
                                Pageable pageable);

    boolean existsByCode(String code);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM ResumeTemplate t WHERE t.id = :id")
    Optional<ResumeTemplate> findForUpdate(Long id);
}
