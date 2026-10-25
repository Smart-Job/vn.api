package org.backend.company.dto.response.admin;

import lombok.Builder;
import lombok.Getter;
import java.util.List;
import org.backend.company.dto.response.CompanyVerificationHistoryResponse;

@Getter
@Builder
public class AdminCompanyVerificationDetailResponse {
    private AdminCompanyDetailResponse company;
    private AdminCompanyVerificationRequestResponse verificationRequest;
    private List<CompanyVerificationHistoryResponse> histories;
}
