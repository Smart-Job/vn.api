package org.backend.application.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.application.entity.ApplicationAiAssessment;
import org.backend.application.enums.ApplicationAiStatus;

import java.time.Instant;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApplicationAiAssessmentResponse(ApplicationAiStatus status, Integer score, String note,
                                              Instant scoredAt, List<ApplicationAiCvReview> reviews) {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static ApplicationAiAssessmentResponse from(ApplicationAiAssessment assessment, boolean includeReviews) {
        if (assessment == null) return null;
        List<ApplicationAiCvReview> reviews = null;
        if (includeReviews && assessment.getReviewsJson() != null) {
            try {
                reviews = MAPPER.readValue(assessment.getReviewsJson(), new TypeReference<>() {});
            } catch (JsonProcessingException exception) {
                throw new IllegalStateException("Invalid saved CV assessment", exception);
            }
        }
        return new ApplicationAiAssessmentResponse(assessment.getStatus(), assessment.getScore(),
                assessment.getNote(), assessment.getScoredAt(), reviews);
    }
}
