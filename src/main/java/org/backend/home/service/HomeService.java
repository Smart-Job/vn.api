package org.backend.home.service;

import org.backend.home.dto.response.HomeCategoryResponse;
import org.backend.home.dto.response.HomeFeaturedJobsResponse;
import org.backend.home.dto.response.HomeResponse;

import java.util.List;

public interface HomeService {

    HomeResponse getHome();

    List<HomeCategoryResponse> getCategories();

    /** Rule ranking only; same as {@code getFeaturedJobs(limit, resumeId, false)}. */
    HomeFeaturedJobsResponse getFeaturedJobs(Integer limit, Long resumeId);

    /** {@code aiRanked}: also let Gemini score the best rule matches; falls back to the rule ranking on failure. */
    HomeFeaturedJobsResponse getFeaturedJobs(Integer limit, Long resumeId, boolean aiRanked);
}
