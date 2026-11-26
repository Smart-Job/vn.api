package org.backend.post.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.backend.common.response.ApiResponse;
import org.backend.post.dto.request.admin.AdminPostFilterRequest;
import org.backend.post.dto.response.AdminPostResponse;
import org.backend.post.service.AdminPostReadService;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/posts")
@PreAuthorize("hasAuthority('post_admin_read')")
@Tag(name = "[Admin] [Post] APIs", description = "Job post monitoring endpoints for Admin")
public class AdminPostController {

    private final AdminPostReadService employerPostService;

    public AdminPostController(AdminPostReadService employerPostService) {
        this.employerPostService = employerPostService;
    }

    @Operation(summary = "Search job posts", description = "Search by recruitment status, company, employer, keyword, moderationStatus and publicationHeld. Includes the latest automatic AI risk assessment when available. Moderation fields remain compatible with the deployed Admin web; an approval is not required before Employer publication.")
    @PostMapping("/search")
    public ResponseEntity<ApiResponse<Page<AdminPostResponse>>> searchPosts(
            @RequestBody(required = false) AdminPostFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                employerPostService.searchAdminPosts(request),
                "EMPLOYER_POST_LIST_SUCCESS"));
    }

    @Operation(summary = "Get job post detail", description = "Get one job post detail for Admin, including its latest automatic AI risk assessment when available.")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<AdminPostResponse>> getPost(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                employerPostService.getAdminPost(id),
                "EMPLOYER_POST_DETAIL_SUCCESS"));
    }
}
