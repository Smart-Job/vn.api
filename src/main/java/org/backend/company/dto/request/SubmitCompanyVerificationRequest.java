package org.backend.company.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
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

    @NotBlank(message = "COMPANY_VALID_BUSINESS_REGISTRATION_DOCUMENT_REQUIRED")
    @Size(max = 500, message = "COMPANY_VALID_BUSINESS_REGISTRATION_DOCUMENT_MAX_500")
    private String businessRegistrationDocumentUrl;
}
