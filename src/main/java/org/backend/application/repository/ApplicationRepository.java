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

import java.util.List;
import java.util.Optional;

public interface ApplicationRepository extends JpaRepository<Application, Long>, JpaSpecificationExecutor<Application> {

    @Override
    @EntityGraph(attributePaths = {"post", "post.company"})
    Page<Application> findAll(Specification<Application> specification, Pageable pageable);

    @EntityGraph(attributePaths = {"post", "post.company", "post.employer", "candidate"})
    Optional<Application> findWithPostById(Long id);

    @EntityGraph(attributePaths = {"post", "post.company"})
    Optional<Application> findByIdAndCandidate_Id(Long id, Long candidateId);

    @EntityGraph(attributePaths = {"post", "post.company", "candidate"})
    Optional<Application> findByIdAndPost_Employer_Id(Long id, Long employerId);

    Optional<Application> findFirstByPost_IdAndCandidate_IdOrderByCreatedAtDesc(Long postId, Long candidateId);

    List<Application> findByPost_IdAndCandidate_IdAndIdNotOrderByCreatedAtDesc(Long postId, Long candidateId, Long id);

    long countByPost_IdAndStatus(Long postId, ApplicationStatus status);

    boolean existsByPost_Id(Long postId);

    @Query("""
            SELECT a.status, COUNT(a) FROM Application a
            WHERE a.post.employer.id = :employerId
              AND (:postId IS NULL OR a.post.id = :postId)
            GROUP BY a.status
            """)
    List<Object[]> countByStatus(@Param("employerId") Long employerId, @Param("postId") Long postId);
}
