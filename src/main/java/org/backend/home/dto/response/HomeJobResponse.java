package org.backend.home.dto.response;

import org.backend.post.dto.response.EmployerPostResponse;

import java.util.List;

/**
 * A featured-job card. {@code matchScore} is null for guests and for job seekers without a resume.
 * With AI ranking {@code matchScore} blends {@code ruleScore} and {@code aiScore}; {@code matchReason} and
 * {@code missingSkills} come from the model. Without it those three are null/empty and
 * {@code matchScore} equals {@code ruleScore}.
 */
public record HomeJobResponse(
        EmployerPostResponse job,
        boolean featured,
        boolean urgentHiring,
        Integer matchScore,
        List<String> matchedSkills,
        Integer ruleScore,
        Integer aiScore,
        String matchReason,
        List<String> missingSkills) {

    public HomeJobResponse(EmployerPostResponse job, boolean featured, boolean urgentHiring, Integer matchScore,
                           List<String> matchedSkills) {
        this(job, featured, urgentHiring, matchScore, matchedSkills, matchScore, null, null, List.of());
    }
}
