package org.backend.post.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.post.dto.request.admin.PostModerateRequest;
import org.backend.post.dto.request.admin.PostRejectRequest;
import org.backend.post.dto.request.admin.PostReviewRequest;
import org.backend.post.dto.response.PostModerationResponse;
import org.backend.post.entity.PostModerationEvent;
import org.backend.post.enums.PostModerationStatus;
import org.backend.post.service.AdminPostModerationService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;

@RestController
@RequestMapping("/api/v1/admin/posts")
@Tag(name = "[Admin] [Post Moderation] APIs")
public class AdminPostModerationController {
    private final AdminPostModerationService moderation;

    public AdminPostModerationController(AdminPostModerationService moderation) {
        this.moderation = moderation;
    }
    @Operation(summary = "Get moderation queue", description = "Optional post-publication review used by the deployed Admin web. PENDING includes only ACTIVE posts of verified, non-deleted companies within publication dates and without a matching decision or explicit hold. This is not an Employer submission or a prerequisite for publication.")
    @GetMapping("/moderation-queue")
    @PreAuthorize("hasAuthority('post_admin_read')")
    public ResponseEntity<ApiResponse<PageResponse<PostModerationResponse>>> queue(
            @RequestParam(defaultValue = "PENDING") PostModerationStatus status,
            @RequestParam(required = false) Long companyId, @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Instant createdFrom, @RequestParam(required = false) Instant createdTo,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        var pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)),
                Sort.by("reviewSubmittedAt").ascending().and(Sort.by("id")));
        return ResponseEntity.ok(ApiResponse.success(moderation.queue(status, companyId, keyword,
                createdFrom, createdTo, pageable), "POST_MODERATION_QUEUE_SUCCESS"));
    }

    @Operation(summary = "Approve post content", description = "Requires expectedVersion and expectedContentRevision from current detail. Company must be verified. Reconsidering REJECTED requires a note. Approval-before-publication is not enforced by this Admin-only change.")
    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('post_admin_review')")
    public ResponseEntity<ApiResponse<PostModerationResponse>> approve(@PathVariable Long id, @Valid @RequestBody PostReviewRequest request) {
        return ResponseEntity.ok(ApiResponse.success(moderation.approve(id, request), "POST_MODERATION_DECISION_SUCCESS"));
    }

    @Operation(summary = "Reject post content", description = "Requires expectedVersion, expectedContentRevision and reason. Optional note is stored separately; stale content returns 409.")
    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('post_admin_review')")
    public ResponseEntity<ApiResponse<PostModerationResponse>> reject(@PathVariable Long id, @Valid @RequestBody PostRejectRequest request) {
        return ResponseEntity.ok(ApiResponse.success(moderation.reject(id, request), "POST_MODERATION_DECISION_SUCCESS"));
    }

    @Operation(summary = "Hide a post", description = "Requires expectedVersion and reason. Adds an explicit publication hold without changing recruitment status.")
    @PostMapping("/{id}/hide")
    @PreAuthorize("hasAuthority('post_admin_moderate')")
    public ResponseEntity<ApiResponse<PostModerationResponse>> hide(@PathVariable Long id, @Valid @RequestBody PostModerateRequest request) {
        return ResponseEntity.ok(ApiResponse.success(moderation.hide(id, request), "POST_MODERATION_DECISION_SUCCESS"));
    }

    @Operation(summary = "Release an explicit publication hold", description = "Requires expectedVersion and reason. Releases HIDDEN or REJECTED without activating, reopening or extending the post. Releasing REJECTED also requires post_admin_review. Old decisions remain in history.")
    @PostMapping("/{id}/restore")
    @PreAuthorize("hasAuthority('post_admin_moderate')")
    public ResponseEntity<ApiResponse<PostModerationResponse>> restore(@PathVariable Long id, @Valid @RequestBody PostModerateRequest request) {
        return ResponseEntity.ok(ApiResponse.success(moderation.restore(id, request), "POST_MODERATION_DECISION_SUCCESS"));
    }

    @Operation(summary = "Get post moderation history", description = "Read decisions, reasons, notes and content snapshots. Zero-based pagination; history cannot be edited or deleted here.")
    @GetMapping("/{id}/moderation-histories")
    @PreAuthorize("hasAuthority('post_admin_read')")
    public ResponseEntity<ApiResponse<PageResponse<PostModerationEvent>>> histories(
            @PathVariable Long id,
            @RequestParam(required = false) Instant occurredFrom,
            @RequestParam(required = false) Instant occurredTo,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(moderation.histories(id, occurredFrom, occurredTo,
                PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)))), "POST_MODERATION_HISTORY_SUCCESS"));
    }
}
