package org.backend.post.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/posts")
@Tag(name = "[Public] [Post] APIs", description = "Public job post endpoints")
public class PublicPostController {

    private final EmployerPostService employerPostService;

    @Operation(summary = "Search open posts", description = "Search posts that are accepting applications")
    @PostMapping("/search")
    public ResponseEntity<ApiResponse<Page<EmployerPostResponse>>> searchPublicPosts(
            @RequestBody(required = false) PublicPostFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                employerPostService.searchPublicPosts(request),
                "PUBLIC_POST_LIST_SUCCESS"));
    }

    @Operation(summary = "Get post detail", description = "Get a published post")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<EmployerPostResponse>> getPublicPost(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                employerPostService.getPublicPost(id),
                "PUBLIC_POST_DETAIL_SUCCESS"));
    }
}
