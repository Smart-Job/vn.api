package org.backend.company.service;

import org.backend.company.dto.request.admin.AdminUpdateCompanyRequest;
import org.backend.company.dto.response.admin.AdminCompanyVerificationDetailResponse;
import org.backend.company.dto.response.admin.AdminCompanyVerificationRequestResponse;
import org.backend.common.response.PageResponse;
import org.backend.company.dto.request.admin.AdminUpdateCompanyVerificationStatusRequest;
import org.backend.company.dto.request.ApproveCompanyVerificationRequest;
import org.backend.company.dto.request.RejectCompanyVerificationRequest;
import org.backend.company.dto.request.SubmitCompanyVerificationRequest;
import org.backend.company.dto.request.UpdateCompanyRequest;
import org.backend.company.dto.response.CompanyResponse;
import org.backend.company.dto.response.CompanyVerificationHistoryResponse;
import org.backend.company.dto.response.CompanyVerificationRequestResponse;
import org.backend.company.dto.response.admin.AdminCompanyDetailResponse;
import org.backend.company.dto.response.admin.AdminCompanyOverviewResponse;
import org.backend.company.dto.response.admin.AdminCompanySummaryResponse;
import org.backend.company.enums.CompanyType;
import org.backend.company.enums.CompanyVerificationRequestStatus;
import org.backend.company.enums.CompanyVerificationStatus;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.time.Instant;

public interface CompanyService {

    PageResponse<AdminCompanyVerificationRequestResponse> getAdminVerificationRequests(
            CompanyVerificationRequestStatus status, Long companyId, String keyword,
            Instant submittedFrom, Instant submittedTo, Pageable pageable);

    default PageResponse<AdminCompanyVerificationRequestResponse> getAdminVerificationRequests(
            CompanyVerificationRequestStatus status, Long companyId, String keyword, Pageable pageable) {
        return getAdminVerificationRequests(status, companyId, keyword, null, null, pageable);
    }

    AdminCompanyVerificationDetailResponse getAdminVerificationRequest(Long requestId);

    CompanyResponse getCurrentEmployerCompany();

    CompanyResponse updateCurrentEmployerCompany(UpdateCompanyRequest request);

    CompanyVerificationRequestResponse submitBusinessRegistration(SubmitCompanyVerificationRequest request);

    AdminCompanyVerificationRequestResponse approveCompanyVerificationRequest(Long requestId, ApproveCompanyVerificationRequest request);

    AdminCompanyVerificationRequestResponse rejectCompanyVerificationRequest(Long requestId, RejectCompanyVerificationRequest request);

    PageResponse<AdminCompanySummaryResponse> getAdminCompanies(
            String keyword,
            CompanyVerificationStatus verificationStatus,
            CompanyType companyType,
            Long ownerUserId,
            Long provinceCode,
            Instant createdFrom,
            Instant createdTo,
            Pageable pageable);

    AdminCompanyDetailResponse getAdminCompanyById(Long companyId);

    AdminCompanyOverviewResponse getAdminCompanyOverview(Long companyId);

    AdminCompanyDetailResponse updateAdminCompany(Long companyId, AdminUpdateCompanyRequest request);

    AdminCompanyDetailResponse updateAdminCompanyVerificationStatus(
            Long companyId,
            AdminUpdateCompanyVerificationStatusRequest request);

    List<CompanyVerificationHistoryResponse> getCompanyVerificationRequestHistories(Long requestId);

    List<CompanyVerificationHistoryResponse> getCompanyVerificationHistories(Long companyId);
}

