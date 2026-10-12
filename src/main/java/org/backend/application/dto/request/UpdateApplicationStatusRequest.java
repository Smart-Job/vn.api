package org.backend.application.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.application.enums.ApplicationStatus;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdateApplicationStatusRequest {

    @NotNull(message = "APPLICATION_VALID_STATUS_REQUIRED")
    private ApplicationStatus toStatus;

    @Size(max = 50, message = "APPLICATION_VALID_REJECTION_REASON_MAX_50")
    private String rejectionReasonCode;

    @Size(max = 1000, message = "APPLICATION_VALID_REJECTION_NOTE_MAX_1000")
    private String rejectionNote;

    private boolean shareReasonWithCandidate;

    @NotNull(message = "APPLICATION_VALID_VERSION_REQUIRED")
    private Long version;
}
