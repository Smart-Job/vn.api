package org.backend.company.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.company.entity.CompanyVerificationHistory;
import org.backend.company.enums.CompanyVerificationRequestStatus;
import org.backend.company.enums.CompanyVerificationStatus;

import java.time.Instant;

@Getter
@Builder
public class CompanyVerificationHistoryResponse {

    private Long id;
    private Long verificationRequestId;
    private Long companyId;
    private Long reviewerUserId;
    private String reviewerName;
    private CompanyVerificationRequestStatus action;
    private CompanyVerificationRequestStatus previousRequestStatus;
    private CompanyVerificationRequestStatus newRequestStatus;
    private CompanyVerificationStatus previousCompanyStatus;
    private CompanyVerificationStatus newCompanyStatus;
    private String rejectionReason;
    private String note;
    private Instant reviewedAt;

    public static CompanyVerificationHistoryResponse from(CompanyVerificationHistory history) {
        if (history == null) {
            return null;
        }

        return CompanyVerificationHistoryResponse.builder()
                .id(history.getId())
                .verificationRequestId(history.getVerificationRequest().getId())
                .companyId(history.getCompany().getId())
                .reviewerUserId(history.getReviewer().getId())
                .reviewerName(history.getReviewer().getFullName())
                .action(history.getAction())
                .previousRequestStatus(history.getPreviousRequestStatus())
                .newRequestStatus(history.getNewRequestStatus())
                .previousCompanyStatus(history.getPreviousCompanyStatus())
                .newCompanyStatus(history.getNewCompanyStatus())
                .rejectionReason(history.getRejectionReason())
                .note(history.getNote())
                .reviewedAt(history.getReviewedAt())
                .build();
    }
}
