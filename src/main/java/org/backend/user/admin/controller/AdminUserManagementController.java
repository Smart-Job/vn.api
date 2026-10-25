package org.backend.user.admin.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.user.admin.dto.request.AdminUpdateUserRequest;
import org.backend.user.admin.dto.request.AdminUpdateUserStatusRequest;
import org.backend.user.admin.dto.response.AdminUserDetailResponse;
import org.backend.user.admin.dto.response.AdminUserOverviewResponse;
import org.backend.user.admin.dto.response.AdminUserSummaryResponse;
import org.backend.user.admin.service.AdminUserManagementService;
import org.backend.user.enums.UserRole;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/users")
@Tag(name = "[Admin] [User Management] APIs", description = "User management endpoints for Admin")
public class AdminUserManagementController {

    private static final int MAX_PAGE_SIZE = 100;

    private final AdminUserManagementService adminUserManagementService;
    private final org.backend.audit.AdminAuditRepository auditRepository;

    @Operation(summary = "Get users", description = "Search, filter and paginate users for admin")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Users retrieved successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied")
    })
    @GetMapping
    @PreAuthorize("hasAuthority('internal_user_read')")
    public ResponseEntity<ApiResponse<PageResponse<AdminUserSummaryResponse>>> getUsers(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) UserRole role,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) Boolean emailVerified,
            @RequestParam(required = false) java.time.Instant createdFrom,
            @RequestParam(required = false) java.time.Instant createdTo,
            @RequestParam(required = false) java.time.Instant lastLoginFrom,
            @RequestParam(required = false) java.time.Instant lastLoginTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDirection) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDirection);

        return ResponseEntity.ok(ApiResponse.success(
                adminUserManagementService.getUsers(keyword, role, active, emailVerified,
                        createdFrom, createdTo, lastLoginFrom, lastLoginTo, pageable),
                "USER_LIST_SUCCESS"));
    }

    @Operation(summary = "Get user detail", description = "Get one user detail for admin")
    @GetMapping("/{userId}")
    @PreAuthorize("hasAuthority('internal_user_read')")
    public ResponseEntity<ApiResponse<AdminUserDetailResponse>> getUserById(@PathVariable Long userId) {
        return ResponseEntity.ok(ApiResponse.success(
                adminUserManagementService.getUserById(userId),
                "USER_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Get user overview", description = "Get admin overview counters for a user")
    @GetMapping("/{userId}/overview")
    @PreAuthorize("hasAuthority('internal_user_read')")
    public ResponseEntity<ApiResponse<AdminUserOverviewResponse>> getUserOverview(@PathVariable Long userId) {
        return ResponseEntity.ok(ApiResponse.success(
                adminUserManagementService.getUserOverview(userId),
                "USER_OVERVIEW_SUCCESS"));
    }

    @Operation(summary = "Update user", description = "Update basic user information for admin")
    @PatchMapping("/{userId}")
    @PreAuthorize("hasAuthority('internal_user_update')")
    public ResponseEntity<ApiResponse<AdminUserDetailResponse>> updateUser(
            @PathVariable Long userId,
            @Valid @RequestBody AdminUpdateUserRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                adminUserManagementService.updateUser(userId, request),
                "USER_UPDATE_SUCCESS"));
    }

    @Operation(summary = "Update user status", description = "Activate or deactivate a user account")
    @PatchMapping("/{userId}/status")
    @PreAuthorize("hasAuthority('internal_user_status_update')")
    public ResponseEntity<ApiResponse<AdminUserDetailResponse>> updateStatus(
            @PathVariable Long userId,
            @Valid @RequestBody AdminUpdateUserStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                adminUserManagementService.updateStatus(userId, request),
                "USER_UPDATE_STATUS_SUCCESS"));
    }

    @PatchMapping("/{userId}/email-verification")
    @PreAuthorize("hasAuthority('internal_user_email_verification_update')")
    public ResponseEntity<ApiResponse<AdminUserDetailResponse>> updateEmailVerification(
            @PathVariable Long userId, @Valid @RequestBody org.backend.user.admin.dto.request.AdminUpdateEmailVerificationRequest request) {
        return ResponseEntity.ok(ApiResponse.success(adminUserManagementService.updateEmailVerification(userId, request)));
    }

    private Pageable buildPageable(int page, int size, String sortBy, String sortDirection) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Sort.Direction direction = "asc".equalsIgnoreCase(sortDirection) ? Sort.Direction.ASC : Sort.Direction.DESC;
        String field=normalizeSortBy(sortBy);
        Sort sort=Sort.by(direction,field);
        if(!"id".equals(field))sort=sort.and(Sort.by(direction,"id"));
        return PageRequest.of(safePage, safeSize,sort);
    }

    @GetMapping("/{userId}/status-histories")
    @PreAuthorize("hasAuthority('internal_user_status_history_read')")
    public ResponseEntity<ApiResponse<PageResponse<org.backend.audit.AdminAuditEvent>>> statusHistories(
            @PathVariable Long userId, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100) throw new org.backend.common.exception.BadRequestException("Invalid pagination");
        var result = auditRepository.findAll((root, query, cb) -> cb.and(
                cb.equal(root.get("targetType"), "USER"), cb.equal(root.get("targetId"), userId),
                cb.equal(root.get("action"), "USER_STATUS_UPDATE")),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "occurredAt", "id")));
        return ResponseEntity.ok(ApiResponse.success(PageResponse.from(result)));
    }

    private String normalizeSortBy(String sortBy) {
        if (sortBy == null || sortBy.isBlank()) {
            return "createdAt";
        }
        return switch (sortBy) {
            case "id", "email", "fullName", "role", "active", "emailVerified", "lastLoginAt", "createdAt", "lastModifiedAt" -> sortBy;
            case "updatedAt" -> "lastModifiedAt";
            default -> "createdAt";
        };
    }
}
