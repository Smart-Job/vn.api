package org.backend.post.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.post.dto.request.CreateEmployerPostRequest;
import org.backend.post.dto.request.EmployerPostFilterRequest;
import org.backend.post.dto.request.UpdateEmployerPostRequest;
import org.backend.post.dto.request.UpdateEmployerPostStatusRequest;
import org.backend.post.dto.response.CreateEmployerPostResponse;
import org.backend.post.dto.response.EmployerPostResponse;
import org.backend.post.dto.response.RecruitmentRoundResponse;
import org.backend.post.service.EmployerPostService;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/employer/posts")
@Tag(name = "[Employer] [Post] APIs", description = "Employer job post endpoints")
public class EmployerPostController {

    private final EmployerPostService employerPostService;

    @Operation(summary = "Search current employer posts", description = "Search posts mapped to the current employer company")
    @PostMapping("/search")
    @PreAuthorize("hasRole('EMPLOYER')")
    public ResponseEntity<ApiResponse<Page<EmployerPostResponse>>> searchCurrentEmployerPosts(
            @RequestBody(required = false) EmployerPostFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                employerPostService.searchCurrentEmployerPosts(request),
                "EMPLOYER_POST_LIST_SUCCESS"));
    }


    @Operation(summary = "Create employer post", description = "Create a post for the verified current employer company")
    @PostMapping
    @PreAuthorize("hasRole('EMPLOYER')")
    public ResponseEntity<ApiResponse<CreateEmployerPostResponse>> createEmployerPost(
            @Valid @RequestBody CreateEmployerPostRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                employerPostService.createEmployerPost(request),
                "EMPLOYER_POST_CREATE_SUCCESS"));
    }

    @Operation(summary = "Get employer post detail", description = "Get a post owned by the current employer company")
    @GetMapping("/{id}")
    @PreAuthorize("hasRole('EMPLOYER')")
    public ResponseEntity<ApiResponse<EmployerPostResponse>> getEmployerPost(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                employerPostService.getEmployerPost(id),
                "EMPLOYER_POST_DETAIL_SUCCESS"));
    }

    @Operation(summary = "List recruitment rounds for an employer post")
    @GetMapping("/{id}/recruitment-rounds")
    @PreAuthorize("hasRole('EMPLOYER')")
    public ResponseEntity<ApiResponse<List<RecruitmentRoundResponse>>> recruitmentRounds(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                employerPostService.recruitmentRounds(id), "EMPLOYER_POST_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Update employer post", description = "Update a post owned by the current employer company")
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('EMPLOYER')")
    public ResponseEntity<ApiResponse<EmployerPostResponse>> updateEmployerPost(
            @PathVariable Long id,
            @Valid @RequestBody UpdateEmployerPostRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                employerPostService.updateEmployerPost(id, request),
                "EMPLOYER_POST_UPDATE_SUCCESS"));
    }

    @Operation(summary = "Update employer post status", description = "Move a post between draft, active and closed")
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('EMPLOYER')")
    public ResponseEntity<ApiResponse<EmployerPostResponse>> updateEmployerPostStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateEmployerPostStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                employerPostService.updateEmployerPostStatus(id, request),
                "EMPLOYER_POST_UPDATE_STATUS_SUCCESS"));
    }

    @Operation(summary = "Delete employer post", description = "Delete a post owned by the current employer company")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('EMPLOYER')")
    public ResponseEntity<ApiResponse<Void>> deleteEmployerPost(@PathVariable Long id) {
        employerPostService.deleteEmployerPost(id);
        return ResponseEntity.ok(ApiResponse.successVoid("EMPLOYER_POST_DELETE_SUCCESS"));
    }
}

