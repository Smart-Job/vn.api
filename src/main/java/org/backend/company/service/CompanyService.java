package org.backend.company.service;

import org.backend.company.dto.request.ApproveCompanyVerificationRequest;
import org.backend.company.dto.request.RejectCompanyVerificationRequest;
import org.backend.company.dto.request.SubmitCompanyVerificationRequest;
import org.backend.company.dto.request.UpdateCompanyRequest;
import org.backend.company.dto.response.CompanyResponse;
import org.backend.company.dto.response.CompanyVerificationHistoryResponse;
import org.backend.company.dto.response.CompanyVerificationRequestResponse;

import java.util.List;

public interface CompanyService {

    CompanyResponse getCurrentEmployerCompany();

    CompanyResponse updateCurrentEmployerCompany(UpdateCompanyRequest request);

    CompanyVerificationRequestResponse submitBusinessRegistration(SubmitCompanyVerificationRequest request);

    CompanyVerificationRequestResponse approveCompanyVerificationRequest(Long requestId, ApproveCompanyVerificationRequest request);

    CompanyVerificationRequestResponse rejectCompanyVerificationRequest(Long requestId, RejectCompanyVerificationRequest request);

    List<CompanyVerificationHistoryResponse> getCompanyVerificationRequestHistories(Long requestId);

    List<CompanyVerificationHistoryResponse> getCompanyVerificationHistories(Long companyId);
}

