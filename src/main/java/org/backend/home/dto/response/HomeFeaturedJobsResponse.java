package org.backend.home.dto.response;

import java.util.List;

/**
 * Featured jobs block. {@code personalized} is true when jobs were picked and ranked from a CV;
 * {@code resumeId}/{@code resumeTitle} then name that CV, otherwise they are null. {@code aiRanked} is true
 * when Gemini scored the jobs; eligible featured posts come first, then highest {@code matchScore} within
 * each group. Without AI, CV-based suggestions keep the featured/rule order but have no match percentage.
 */
public record HomeFeaturedJobsResponse(
        boolean personalized,
        Long resumeId,
        String resumeTitle,
        List<HomeJobResponse> jobs,
        boolean aiRanked) {

    public HomeFeaturedJobsResponse(boolean personalized, Long resumeId, String resumeTitle,
                                    List<HomeJobResponse> jobs) {
        this(personalized, resumeId, resumeTitle, jobs, false);
    }
}
