package org.backend.home.dto.response;

import org.backend.post.dto.response.EmployerPostResponse;

import java.util.List;

/**
 * A featured-job card. {@code matchScore} equals {@code aiScore} and is null without an AI assessment.
 * {@code ruleScore} is only used to shortlist posts; it never supplies the displayed match percentage.
 * {@code matchReason} and {@code missingSkills} come from the model.
 */
public record HomeJobResponse(
        EmployerPostResponse job,
        boolean featured,
        Integer matchScore,
        List<String> matchedSkills,
        Integer ruleScore,
        Integer aiScore,
        String matchReason,
        List<String> missingSkills) {

    public HomeJobResponse(EmployerPostResponse job, boolean featured, Integer matchScore,
                           List<String> matchedSkills) {
        this(job, featured, matchScore, matchedSkills, null, matchScore, null, List.of());
    }
}
