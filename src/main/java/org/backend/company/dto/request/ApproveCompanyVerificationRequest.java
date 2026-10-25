package org.backend.company.dto.request;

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
public class ApproveCompanyVerificationRequest {

    @jakarta.validation.constraints.NotNull
    @jakarta.validation.constraints.PositiveOrZero
    private Long expectedVersion;

    @Size(max = 500, message = "COMPANY_VALID_VERIFICATION_NOTE_MAX_500")
    private String note;
}
