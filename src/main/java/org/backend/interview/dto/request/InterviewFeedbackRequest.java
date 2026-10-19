package org.backend.interview.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.interview.enums.FeedbackNextStep;
import org.backend.interview.enums.InterviewResult;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class InterviewFeedbackRequest {

    @NotNull(message = "INTERVIEW_VALID_TECHNICAL_SCORE_REQUIRED")
    @Min(value = 1, message = "INTERVIEW_VALID_SCORE_RANGE")
    @Max(value = 5, message = "INTERVIEW_VALID_SCORE_RANGE")
    private Integer technicalScore;

    @NotNull(message = "INTERVIEW_VALID_COMMUNICATION_SCORE_REQUIRED")
    @Min(value = 1, message = "INTERVIEW_VALID_SCORE_RANGE")
    @Max(value = 5, message = "INTERVIEW_VALID_SCORE_RANGE")
    private Integer communicationScore;

    @Min(value = 1, message = "INTERVIEW_VALID_SCORE_RANGE")
    @Max(value = 5, message = "INTERVIEW_VALID_SCORE_RANGE")
    private Integer englishScore;

    @Size(max = 3000, message = "INTERVIEW_VALID_COMMENT_MAX_3000")
    private String comment;

    @NotNull(message = "INTERVIEW_VALID_RESULT_REQUIRED")
    private InterviewResult result;

    @NotNull(message = "INTERVIEW_VALID_NEXT_STEP_REQUIRED")
    private FeedbackNextStep nextStep;

    /** Khi REJECT: cho ứng viên thấy lý do "Chưa đạt vòng phỏng vấn". */
    private boolean shareResultWithCandidate;
}
