package org.backend.interview.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;
import org.backend.application.enums.ApplicationStatus;
import org.backend.interview.entity.InterviewFeedback;
import org.backend.interview.enums.FeedbackNextStep;
import org.backend.interview.enums.InterviewResult;

import java.time.Instant;

@Getter
@Builder(toBuilder = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class InterviewFeedbackResponse {
    private Long id;
    private Long interviewId;
    private Integer technicalScore;
    private Integer communicationScore;
    private Integer englishScore;
    private String comment;
    private InterviewResult result;
    private FeedbackNextStep nextStep;
    private boolean shareResultWithCandidate;
    private Instant appliedToApplicationAt;
    private String authorName;
    private Instant createdAt;
    private Instant lastModifiedAt;

    /** Chỉ có trong response của PUT feedback. */
    private Boolean applicationUpdated;
    private ApplicationStatus applicationStatus;
    private Integer nextRoundNo;

    public static InterviewFeedbackResponse from(InterviewFeedback feedback) {
        if (feedback == null) return null;
        return InterviewFeedbackResponse.builder()
                .id(feedback.getId())
                .interviewId(feedback.getInterview().getId())
                .technicalScore(feedback.getTechnicalScore())
                .communicationScore(feedback.getCommunicationScore())
                .englishScore(feedback.getEnglishScore())
                .comment(feedback.getComment())
                .result(feedback.getResult())
                .nextStep(feedback.getNextStep())
                .shareResultWithCandidate(feedback.isShareResultWithCandidate())
                .appliedToApplicationAt(feedback.getAppliedToApplicationAt())
                .authorName(feedback.getAuthor() == null ? null : feedback.getAuthor().getFullName())
                .createdAt(feedback.getCreatedAt())
                .lastModifiedAt(feedback.getLastModifiedAt())
                .build();
    }
}
