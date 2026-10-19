package org.backend.interview.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RescheduleAcceptRequest {

    @NotNull(message = "INTERVIEW_VALID_SELECTED_TIME_REQUIRED")
    private Instant selectedTime;

    private boolean confirmConflict;
}
