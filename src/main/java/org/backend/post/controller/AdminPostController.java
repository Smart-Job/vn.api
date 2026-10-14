package org.backend.post.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.post.dto.request.EmployerPostFilterRequest;
import org.backend.post.dto.response.EmployerPostResponse;
import org.backend.post.service.EmployerPostService;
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
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/posts")
@PreAuthorize("hasAuthority('post_admin_read')")
@Tag(name = "[Admin] [Post] APIs", description = "Job post monitoring endpoints for Admin")
public class AdminPostController {

    private final EmployerPostService employerPostService;

    @Operation(summary = "Search job posts", description = "Search all job posts by admin filters")
    @PostMapping("/search")
    public ResponseEntity<ApiResponse<Page<EmployerPostResponse>>> searchPosts(
            @RequestBody(required = false) EmployerPostFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                employerPostService.searchAdminPosts(request),
                "EMPLOYER_POST_LIST_SUCCESS"));
    }

    @Operation(summary = "Get job post detail", description = "Get one job post detail for admin")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<EmployerPostResponse>> getPost(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                employerPostService.getAdminPost(id),
                "EMPLOYER_POST_DETAIL_SUCCESS"));
    }
}
