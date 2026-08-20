package org.backend.user.admin.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.user.admin.dto.request.AdminReplaceUserRolesRequest;
import org.backend.user.admin.dto.request.AdminUpdateEmailVerificationRequest;
import org.backend.user.admin.dto.request.AdminUpdateUserProfileRequest;
import org.backend.user.admin.dto.request.AdminUpdateUserStatusRequest;
import org.backend.user.admin.dto.response.AdminUserDetailResponse;
import org.backend.user.admin.dto.response.AdminUserSummaryResponse;
import org.backend.user.admin.enums.UserAccountStatus;
import org.backend.user.admin.service.AdminUserManagementService;
import org.backend.user.enums.UserRole;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/users")
@Tag(name = "[Admin] [User Management] APIs", description = "Admin user lifecycle management")
public class AdminUserManagementController {

    private static final int MAX_PAGE_SIZE = 100;

    private final AdminUserManagementService adminUserManagementService;

    @Operation(summary = "Search users", description = "Search and filter users for admin management")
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
            @RequestParam(required = false) UserAccountStatus status,
            @RequestParam(required = false) Boolean emailVerified,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdTo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant lastLoginFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant lastLoginTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDirection) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDirection);

        return ResponseEntity.ok(ApiResponse.success(
                adminUserManagementService.getUsers(
                        keyword,
                        role,
                        status,
                        emailVerified,
                        createdFrom,
                        createdTo,
                        lastLoginFrom,
                        lastLoginTo,
                        pageable),
                "Lấy danh sách người dùng thành công"));
    }

    @Operation(summary = "Get user detail", description = "Get user detail for admin management")
    @GetMapping("/{userId}")
    @PreAuthorize("hasAuthority('internal_user_read')")
    public ResponseEntity<ApiResponse<AdminUserDetailResponse>> getUserById(@PathVariable Long userId) {
        return ResponseEntity.ok(ApiResponse.success(
                adminUserManagementService.getUserById(userId),
                "Lấy thông tin người dùng thành công"));
    }

    @Operation(summary = "Update user profile", description = "Update basic user profile")
    @PatchMapping("/{userId}/profile")
    @PreAuthorize("hasAuthority('internal_user_update')")
    public ResponseEntity<ApiResponse<AdminUserDetailResponse>> updateProfile(
            @PathVariable Long userId,
            @Valid @RequestBody AdminUpdateUserProfileRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                adminUserManagementService.updateProfile(userId, request),
                "Cập nhật thông tin người dùng thành công"));
    }

    @Operation(summary = "Update user status", description = "Activate, deactivate, or move user to pending verification")
    @PatchMapping("/{userId}/status")
    @PreAuthorize("hasAuthority('internal_user_update')")
    public ResponseEntity<ApiResponse<AdminUserDetailResponse>> updateStatus(
            @PathVariable Long userId,
            @Valid @RequestBody AdminUpdateUserStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                adminUserManagementService.updateStatus(userId, request),
                "Cập nhật trạng thái người dùng thành công"));
    }

    @Operation(summary = "Update email verification", description = "Manually update user email verification status")
    @PatchMapping("/{userId}/email-verification")
    @PreAuthorize("hasAuthority('internal_user_update')")
    public ResponseEntity<ApiResponse<AdminUserDetailResponse>> updateEmailVerification(
            @PathVariable Long userId,
            @Valid @RequestBody AdminUpdateEmailVerificationRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                adminUserManagementService.updateEmailVerification(userId, request),
                "Cập nhật trạng thái xác thực email thành công"));
    }

    @Operation(summary = "Replace user roles", description = "Replace assigned roles for a user")
    @PatchMapping("/{userId}/roles")
    @PreAuthorize("hasAuthority('internal_user_assign_role') and hasAuthority('internal_user_remove_role')")
    public ResponseEntity<ApiResponse<AdminUserDetailResponse>> replaceRoles(
            @PathVariable Long userId,
            @Valid @RequestBody AdminReplaceUserRolesRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                adminUserManagementService.replaceRoles(userId, request),
                "Cập nhật vai trò người dùng thành công"));
    }

    @Operation(summary = "Revoke user sessions", description = "Revoke all active refresh tokens of a user")
    @DeleteMapping("/{userId}/sessions")
    @PreAuthorize("hasAuthority('internal_user_update')")
    public ResponseEntity<ApiResponse<Integer>> revokeSessions(@PathVariable Long userId) {
        return ResponseEntity.ok(ApiResponse.success(
                adminUserManagementService.revokeSessions(userId),
                "Thu hồi phiên đăng nhập người dùng thành công"));
    }

    @Operation(summary = "Soft delete user", description = "Soft delete user without removing historical data")
    @DeleteMapping("/{userId}")
    @PreAuthorize("hasAuthority('internal_user_delete')")
    public ResponseEntity<ApiResponse<Void>> softDeleteUser(@PathVariable Long userId) {
        adminUserManagementService.softDeleteUser(userId);
        return ResponseEntity.ok(ApiResponse.successVoid("Xóa người dùng thành công"));
    }

    private Pageable buildPageable(int page, int size, String sortBy, String sortDirection) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Sort.Direction direction = "asc".equalsIgnoreCase(sortDirection) ? Sort.Direction.ASC : Sort.Direction.DESC;

        return PageRequest.of(safePage, safeSize, Sort.by(direction, normalizeSortBy(sortBy)));
    }

    private String normalizeSortBy(String sortBy) {
        if (sortBy == null || sortBy.isBlank()) {
            return "createdAt";
        }

        return switch (sortBy) {
            case "email", "fullName", "role", "active", "emailVerified", "lastLoginAt", "createdAt", "lastModifiedAt" -> sortBy;
            case "updatedAt" -> "lastModifiedAt";
            default -> "createdAt";
        };
    }
}
