package org.backend.interview.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.address.dto.request.AddressRequest;
import org.backend.interview.enums.InterviewType;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class InterviewRequest {

    @NotNull(message = "INTERVIEW_VALID_TYPE_REQUIRED")
    private InterviewType type;

    @NotNull(message = "INTERVIEW_VALID_SCHEDULED_AT_REQUIRED")
    private Instant scheduledAt;

    @NotNull(message = "INTERVIEW_VALID_DURATION_REQUIRED")
    @Min(value = 15, message = "INTERVIEW_VALID_DURATION_RANGE")
    @Max(value = 240, message = "INTERVIEW_VALID_DURATION_RANGE")
    private Integer durationMinutes;

    @Size(max = 100, message = "INTERVIEW_VALID_ROUND_TITLE_MAX_100")
    private String roundTitle;

    /** Bắt buộc khi ONSITE, bỏ qua khi ONLINE. */
    @Valid
    private AddressRequest address;

    @Size(max = 255, message = "INTERVIEW_VALID_CONTACT_INFO_MAX_255")
    private String contactInfo;

    @Size(max = 2000, message = "INTERVIEW_VALID_NOTE_MAX_2000")
    private String noteForCandidate;

    /** Gửi lại true để vẫn tạo / dời lịch dù bị trùng lịch. */
    private boolean confirmConflict;
}
