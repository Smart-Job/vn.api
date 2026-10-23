package org.backend.company.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.company.entity.CompanyVerificationHistory;
import org.backend.company.entity.CompanyVerificationRequest;
import org.backend.company.enums.CompanyVerificationRequestStatus;
import org.backend.file.service.FileUrlResolver;

import java.time.Instant;

@Getter
@Builder
public class CompanyVerificationRequestResponse {

    private Long id;
    private Long companyId;
    private Long businessRegistrationDocumentFileId;
    private String businessRegistrationDocumentUrl;
    private CompanyVerificationRequestStatus status;
    private Instant submittedAt;
    private Instant reviewedAt;
    private String rejectionReason;
    private Long reviewerUserId;
    private String reviewerName;
    private String note;

    public static CompanyVerificationRequestResponse from(CompanyVerificationRequest request) {
        if (request == null) {
            return null;
        }

        return CompanyVerificationRequestResponse.builder()
                .id(request.getId())
                .companyId(request.getCompany().getId())
                .businessRegistrationDocumentFileId(request.getBusinessRegistrationDocumentFileId())
                .businessRegistrationDocumentUrl(FileUrlResolver.absolute(request.getBusinessRegistrationDocumentUrl()))
                .status(request.getStatus())
                .submittedAt(request.getSubmittedAt())
                .reviewedAt(request.getReviewedAt())
                .rejectionReason(request.getRejectionReason())
                .build();
    }

    public static CompanyVerificationRequestResponse from(
            CompanyVerificationRequest request,
            CompanyVerificationHistory history) {
        if (request == null) {
            return null;
        }

        return CompanyVerificationRequestResponse.builder()
                .id(request.getId())
                .companyId(request.getCompany().getId())
                .businessRegistrationDocumentFileId(request.getBusinessRegistrationDocumentFileId())
                .businessRegistrationDocumentUrl(FileUrlResolver.absolute(request.getBusinessRegistrationDocumentUrl()))
                .status(request.getStatus())
                .submittedAt(request.getSubmittedAt())
                .reviewedAt(request.getReviewedAt())
                .rejectionReason(request.getRejectionReason())
                .reviewerUserId(history == null || history.getReviewer() == null ? null : history.getReviewer().getId())
                .reviewerName(history == null || history.getReviewer() == null ? null : history.getReviewer().getFullName())
                .note(history == null ? null : history.getNote())
                .build();
    }
}
