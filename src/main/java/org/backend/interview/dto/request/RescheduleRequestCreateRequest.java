package org.backend.interview.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RescheduleRequestCreateRequest {

    @NotEmpty(message = "INTERVIEW_VALID_PROPOSED_TIMES_RANGE")
    @Size(max = 3, message = "INTERVIEW_VALID_PROPOSED_TIMES_RANGE")
    private List<@NotNull(message = "INTERVIEW_VALID_PROPOSED_TIMES_RANGE") Instant> proposedTimes;

    @NotBlank(message = "INTERVIEW_VALID_REASON_REQUIRED")
    @Size(max = 500, message = "INTERVIEW_VALID_REASON_MAX_500")
    private String reason;

    private boolean confirmConflict;
}
