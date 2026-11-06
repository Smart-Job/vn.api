package org.backend.post.dto.response;

import java.time.Instant;
import java.util.List;

/** Persisted automatic screening result. Admin must make every moderation decision. */
public record AdminPostRiskReviewResponse(
        Long postId,
        String riskLevel,
        int riskScore,
        String summary,
        String recommendedAction,
        List<Finding> findings,
        boolean humanDecisionRequired,
        Instant analyzedAt,
        String modelVersion) {

    public record Finding(String category, String severity, String evidence, String explanation) {}
}
