package org.backend.post.dto.response;

import org.backend.post.enums.AdminPostRiskAssessmentStatus;

public record AdminPostRiskAssessmentResponse(
        AdminPostRiskAssessmentStatus status,
        AdminPostRiskReviewResponse result) {}
