package org.backend.home.service;

import org.backend.home.dto.response.HomeCategoryResponse;
import org.backend.home.dto.response.HomeFeaturedJobsResponse;
import org.backend.home.dto.response.HomeResponse;

import java.util.List;

public interface HomeService {

    HomeResponse getHome();

    List<HomeCategoryResponse> getCategories();

    HomeFeaturedJobsResponse getFeaturedJobs(Integer limit, Long resumeId);
}
