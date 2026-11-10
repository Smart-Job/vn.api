package org.backend.resume.repository;

import org.backend.resume.entity.ResumeTemplate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.LockModeType;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.time.Instant;

public interface ResumeTemplateRepository extends JpaRepository<ResumeTemplate, Long>, JpaSpecificationExecutor<ResumeTemplate> {
    Optional<ResumeTemplate> findByCode(String code);
    Optional<ResumeTemplate> findFirstByActiveTrueAndCurrentRevisionIsNotNullOrderByIdAsc();

    Optional<ResumeTemplate> findByIdAndActiveTrue(Long id);

    default Page<ResumeTemplate> search(String keyword, Boolean active, Instant createdFrom,
                                        Instant createdTo, Pageable pageable) {
        Specification<ResumeTemplate> filters = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            if (keyword != null) {
                String pattern = "%" + keyword.toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("code")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("nameEn")), pattern)));
            }
            if (createdFrom != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), createdFrom));
            }
            if (createdTo != null) {
                predicates.add(cb.lessThan(root.get("createdAt"), createdTo));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return findAll(filters, pageable);
    }

    boolean existsByCode(String code);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM ResumeTemplate t WHERE t.id = :id")
    Optional<ResumeTemplate> findForUpdate(Long id);
}
