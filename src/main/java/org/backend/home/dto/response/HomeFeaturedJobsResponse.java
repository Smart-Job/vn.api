package org.backend.home.dto.response;

import java.util.List;

/**
 * Featured jobs block. {@code personalized} is true when jobs were picked and ranked from a CV;
 * {@code resumeId}/{@code resumeTitle} then name that CV, otherwise they are null.
 */
public record HomeFeaturedJobsResponse(
        boolean personalized,
        Long resumeId,
        String resumeTitle,
        List<HomeJobResponse> jobs) {
}
