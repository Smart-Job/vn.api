package org.backend.company.dto.response.admin;

import lombok.Builder;
import lombok.Getter;
import org.backend.company.entity.CompanyVerificationRequest;
import org.backend.company.enums.CompanyVerificationRequestStatus;
import org.backend.company.service.CompanyAdminProjection;
import org.backend.file.service.FileUrlResolver;

import java.time.Instant;

/** Admin dossier projection; the Employer response keeps its existing contract. */
@Getter
@Builder
public class AdminCompanyVerificationRequestResponse {
    private Long id;
    private long version;
    private String companyName;
    private String taxCode;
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

    public static AdminCompanyVerificationRequestResponse from(
            CompanyVerificationRequest request, CompanyAdminProjection.RequestMetadata metadata) {
        return AdminCompanyVerificationRequestResponse.builder()
                .id(request.getId()).version(metadata.version())
                .companyName(request.getCompany().getName()).taxCode(request.getCompany().getTaxCode())
                .companyId(request.getCompany().getId())
                .businessRegistrationDocumentFileId(request.getBusinessRegistrationDocumentFileId())
                .businessRegistrationDocumentUrl(FileUrlResolver.absolute(request.getBusinessRegistrationDocumentUrl()))
                .status(request.getStatus()).submittedAt(request.getSubmittedAt()).reviewedAt(request.getReviewedAt())
                .rejectionReason(request.getRejectionReason()).reviewerUserId(metadata.reviewerUserId())
                .reviewerName(metadata.reviewerName()).note(metadata.note()).build();
    }
}
