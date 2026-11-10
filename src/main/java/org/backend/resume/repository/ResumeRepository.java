package org.backend.resume.repository;

import jakarta.persistence.LockModeType;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.backend.resume.entity.Resume;
import org.backend.resume.enums.ResumeSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public interface ResumeRepository extends JpaRepository<Resume, Long>, JpaSpecificationExecutor<Resume> {
    @EntityGraph(attributePaths = {"templateRevision", "templateRevision.template"})
    Optional<Resume> findByIdAndUser_Id(Long id, Long userId);

    default Page<Resume> searchOwned(Long userId, String keyword, Boolean primary,
                                     String templateCode, ResumeSource resumeSource,
                                     Instant createdFrom, Instant createdTo, Pageable pageable) {
        Specification<Resume> filters = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("user").get("id"), userId));
            if (keyword != null) {
                predicates.add(cb.like(cb.lower(root.get("title")), "%" + keyword + "%"));
            }
            if (primary != null) {
                predicates.add(cb.equal(root.get("primary"), primary));
            }
            if (templateCode != null) {
                predicates.add(cb.equal(root.get("resumeSource"), ResumeSource.BUILDER));
                predicates.add(cb.equal(root.join("templateRevision", JoinType.LEFT)
                        .join("template", JoinType.LEFT).get("code"), templateCode));
            }
            if (resumeSource != null) {
                predicates.add(cb.equal(root.get("resumeSource"), resumeSource));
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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Resume r WHERE r.id = :id AND r.user.id = :userId")
    Optional<Resume> findOwnedForUpdate(@Param("id") Long id, @Param("userId") Long userId);
    long countByUser_Id(Long userId);
    @EntityGraph(attributePaths = {"templateRevision", "templateRevision.template"})
    List<Resume> findByUser_IdOrderByLastModifiedAtDesc(Long userId);
    Optional<Resume> findByUser_IdAndPrimaryTrue(Long userId);
}
