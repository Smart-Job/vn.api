package org.backend.application.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SendOfferRequest {

    @NotBlank(message = "APPLICATION_VALID_OFFER_POSITION_REQUIRED")
    @Size(max = 200, message = "APPLICATION_VALID_OFFER_POSITION_MAX_200")
    private String position;

    /** VND / tháng. */
    @NotNull(message = "APPLICATION_VALID_OFFER_SALARY_REQUIRED")
    @Positive(message = "APPLICATION_VALID_OFFER_SALARY_POSITIVE")
    private Long salary;

    @NotNull(message = "APPLICATION_VALID_OFFER_START_DATE_REQUIRED")
    private LocalDate startDate;

    @Size(max = 2000, message = "APPLICATION_VALID_OFFER_NOTE_MAX_2000")
    private String note;

    @NotNull(message = "APPLICATION_VALID_OFFER_EXPIRES_AT_REQUIRED")
    private Instant expiresAt;

    /** Phiên bản của đơn ({@code ApplicationResponse.version}). */
    @NotNull(message = "APPLICATION_VALID_VERSION_REQUIRED")
    private Long version;
}
