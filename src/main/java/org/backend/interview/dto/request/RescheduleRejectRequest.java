package org.backend.interview.dto.request;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RescheduleRejectRequest {

    @Size(max = 500, message = "INTERVIEW_VALID_NOTE_MAX_500")
    private String note;
}
