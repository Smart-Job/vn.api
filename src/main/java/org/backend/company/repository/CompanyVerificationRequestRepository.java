package org.backend.company.repository;

import org.backend.company.entity.CompanyVerificationRequest;
import org.backend.company.enums.CompanyVerificationRequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CompanyVerificationRequestRepository extends JpaRepository<CompanyVerificationRequest, Long> {

    boolean existsByCompanyIdAndStatus(Long companyId, CompanyVerificationRequestStatus status);

    Optional<CompanyVerificationRequest> findFirstByCompanyIdOrderBySubmittedAtDesc(Long companyId);
}
