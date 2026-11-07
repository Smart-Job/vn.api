package org.backend.post.dto.response;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

/** Flat, additive Admin response; Employer and public response contracts stay unchanged. */
public record AdminPostResponse(@JsonUnwrapped EmployerPostResponse post,
                                @JsonUnwrapped AdminPostAdditionalFields additionalFields,
                                @JsonUnwrapped AdminPostReviewFields review,
                                Boolean additionalContentCurrent,
                                AdminPostRiskAssessmentResponse riskAssessment) {
    public AdminPostResponse(EmployerPostResponse post, AdminPostAdditionalFields additionalFields,
                             AdminPostReviewFields review, Boolean additionalContentCurrent) {
        this(post, additionalFields, review, additionalContentCurrent, null);
    }
}
