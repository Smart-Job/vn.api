package org.backend.home.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.home.dto.response.HomeCategoryResponse;
import org.backend.home.dto.response.HomeFeaturedJobsResponse;
import org.backend.home.dto.response.HomeResponse;
import org.backend.home.service.HomeService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/home")
@Tag(name = "[Public] [Home] APIs", description = "Home screen endpoints")
public class HomeController {

    private final HomeService homeService;

    @Operation(summary = "Get home summary", description = "Stats, popular search keywords and top categories")
    @GetMapping
    public ResponseEntity<ApiResponse<HomeResponse>> getHome() {
        return ResponseEntity.ok(ApiResponse.success(homeService.getHome(), "HOME_SUMMARY_SUCCESS"));
    }

    @Operation(summary = "List job categories", description = "All categories with their open job counts")
    @GetMapping("/categories")
    public ResponseEntity<ApiResponse<List<HomeCategoryResponse>>> getCategories() {
        return ResponseEntity.ok(ApiResponse.success(homeService.getCategories(), "HOME_CATEGORY_LIST_SUCCESS"));
    }

    @Operation(summary = "Get featured jobs",
            description = "Featured/newest open jobs. A signed-in job seeker with a CV gets the jobs that fit "
                    + "that CV (minus ones already applied to): AI score >= 30, featured posts first, then highest "
                    + "AI score within each group. With no CV matches, show general featured/newest posts without "
                    + "match percentages. resumeId picks the CV "
                    + "(default: primary, else latest). Rules shortlist posts; Gemini reads the full CV and posts "
                    + "and supplies matchScore directly (slower on first call, cached afterwards). With ai=false "
                    + "or an AI failure, CV-based suggestions have matchScore=null, so hide the percentage badge. "
                    + "aiRanked in the response says whether the model was used.")
    @GetMapping("/featured-jobs")
    public ResponseEntity<ApiResponse<HomeFeaturedJobsResponse>> getFeaturedJobs(
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) Long resumeId,
            @RequestParam(defaultValue = "true") boolean ai) {
        return ResponseEntity.ok(ApiResponse.success(homeService.getFeaturedJobs(limit, resumeId, ai),
                "HOME_FEATURED_JOB_LIST_SUCCESS"));
    }
}
