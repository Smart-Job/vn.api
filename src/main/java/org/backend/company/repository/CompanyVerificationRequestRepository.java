package org.backend.company.repository;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.backend.company.entity.CompanyVerificationRequest;
import org.backend.company.enums.CompanyVerificationRequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CompanyVerificationRequestRepository extends JpaRepository<CompanyVerificationRequest, Long>, JpaSpecificationExecutor<CompanyVerificationRequest> {

    @Query("select r.company.id from CompanyVerificationRequest r where r.id = :id")
    Optional<Long> findCompanyId(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from CompanyVerificationRequest r where r.id = :id")
    Optional<CompanyVerificationRequest> findForUpdate(@Param("id") Long id);

    @Override
    @EntityGraph(attributePaths = {"company"})
    Page<CompanyVerificationRequest> findAll(
            Specification<CompanyVerificationRequest> spec,
            Pageable pageable);

    boolean existsByCompanyIdAndStatus(Long companyId, CompanyVerificationRequestStatus status);

    Optional<CompanyVerificationRequest> findFirstByCompanyIdOrderBySubmittedAtDescIdDesc(Long companyId);
}
