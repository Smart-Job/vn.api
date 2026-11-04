package org.backend.post.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.payment.config.PaymentProperties;
import org.backend.payment.service.PostStatsService;
import org.backend.post.dto.request.PublicPostFilterRequest;
import org.backend.post.dto.response.EmployerPostResponse;
import org.backend.post.service.EmployerPostService;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/posts")
@Tag(name = "[Public] [Post] APIs", description = "Public job post endpoints")
public class PublicPostController {

    private final EmployerPostService employerPostService;
    private final PostStatsService postStatsService;
    private final PaymentProperties paymentProperties;

    @Operation(summary = "Search open posts", description = "Search posts that are accepting applications")
    @PostMapping("/search")
    public ResponseEntity<ApiResponse<Page<EmployerPostResponse>>> searchPublicPosts(
            @RequestBody(required = false) PublicPostFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                employerPostService.searchPublicPosts(request),
                "PUBLIC_POST_LIST_SUCCESS"));
    }

    @Operation(summary = "Featured posts", description = "Featured open posts matching the same filters, rotated hourly. "
            + "Search page 1 uses the default limit (3), the home page passes limit=8")
    @PostMapping("/featured/search")
    public ResponseEntity<ApiResponse<List<EmployerPostResponse>>> searchFeaturedPosts(
            @RequestBody(required = false) PublicPostFilterRequest request,
            @RequestParam(required = false) Integer limit) {
        int max = paymentProperties.getFeatured().getHomeSlots();
        int size = limit == null ? paymentProperties.getFeatured().getSearchSlots() : Math.min(Math.max(limit, 1), max);
        return ResponseEntity.ok(ApiResponse.success(
                employerPostService.searchFeaturedPosts(request, size),
                "FEATURED_POST_LIST_SUCCESS"));
    }

    @Operation(summary = "Get post detail", description = "Get a published post")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<EmployerPostResponse>> getPublicPost(@PathVariable Long id) {
        EmployerPostResponse post = employerPostService.getPublicPost(id);
        postStatsService.recordView(id);
        return ResponseEntity.ok(ApiResponse.success(post, "PUBLIC_POST_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Find similar jobs", description = "Open jobs related to the given public post, most similar first. Default 6, maximum 12.")
    @GetMapping("/{id}/similar")
    public ResponseEntity<ApiResponse<List<EmployerPostResponse>>> getSimilarPosts(
            @PathVariable Long id,
            @RequestParam(required = false) Integer limit) {
        int size = limit == null ? 6 : Math.min(Math.max(limit, 1), 12);
        return ResponseEntity.ok(ApiResponse.success(
                employerPostService.findSimilarPublicPosts(id, size),
                "PUBLIC_POST_LIST_SUCCESS"));
    }
}
