package org.backend.company.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SubmitCompanyVerificationRequest {

    @NotNull(message = "COMPANY_VALID_BUSINESS_REGISTRATION_DOCUMENT_REQUIRED")
    private Long businessRegistrationDocumentFileId;
}
