package org.backend.home.dto.response;

import org.backend.post.dto.response.EmployerPostResponse;

import java.util.List;

/**
 * A featured-job card. {@code matchScore} is null for guests and for job seekers without a resume.
 */
public record HomeJobResponse(
        EmployerPostResponse job,
        boolean featured,
        boolean urgentHiring,
        Integer matchScore,
        List<String> matchedSkills) {
}
