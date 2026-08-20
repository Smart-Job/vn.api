package org.backend.user.admin.service;

import org.backend.common.response.PageResponse;
import org.backend.user.admin.dto.request.AdminReplaceUserRolesRequest;
import org.backend.user.admin.dto.request.AdminUpdateEmailVerificationRequest;
import org.backend.user.admin.dto.request.AdminUpdateUserProfileRequest;
import org.backend.user.admin.dto.request.AdminUpdateUserStatusRequest;
import org.backend.user.admin.dto.response.AdminUserDetailResponse;
import org.backend.user.admin.dto.response.AdminUserSummaryResponse;
import org.backend.user.admin.enums.UserAccountStatus;
import org.backend.user.enums.UserRole;
import org.springframework.data.domain.Pageable;

import java.time.Instant;

public interface AdminUserManagementService {

    PageResponse<AdminUserSummaryResponse> getUsers(
            String keyword,
            UserRole role,
            UserAccountStatus status,
            Boolean emailVerified,
            Instant createdFrom,
            Instant createdTo,
            Instant lastLoginFrom,
            Instant lastLoginTo,
            Pageable pageable);

    AdminUserDetailResponse getUserById(Long userId);

    AdminUserDetailResponse updateProfile(Long userId, AdminUpdateUserProfileRequest request);

    AdminUserDetailResponse updateStatus(Long userId, AdminUpdateUserStatusRequest request);

    AdminUserDetailResponse updateEmailVerification(Long userId, AdminUpdateEmailVerificationRequest request);

    AdminUserDetailResponse replaceRoles(Long userId, AdminReplaceUserRolesRequest request);

    int revokeSessions(Long userId);

    void softDeleteUser(Long userId);
}
