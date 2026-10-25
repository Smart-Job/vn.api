package org.backend.company.repository;

import org.backend.company.entity.CompanyVerificationHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CompanyVerificationHistoryRepository extends JpaRepository<CompanyVerificationHistory, Long> {

    List<CompanyVerificationHistory> findByVerificationRequestIdOrderByReviewedAtDesc(Long verificationRequestId);

    List<CompanyVerificationHistory> findByVerificationRequestIdOrderByReviewedAtDescIdDesc(Long verificationRequestId);

    List<CompanyVerificationHistory> findByCompanyIdOrderByReviewedAtDesc(Long companyId);

    List<CompanyVerificationHistory> findByCompanyIdOrderByReviewedAtDescIdDesc(Long companyId);
}
