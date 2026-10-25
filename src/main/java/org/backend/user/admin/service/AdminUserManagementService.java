package org.backend.user.admin.service;

import org.backend.common.response.PageResponse;
import org.backend.user.admin.dto.request.AdminUpdateUserRequest;
import org.backend.user.admin.dto.request.AdminUpdateUserStatusRequest;
import org.backend.user.admin.dto.response.AdminUserDetailResponse;
import org.backend.user.admin.dto.response.AdminUserOverviewResponse;
import org.backend.user.admin.dto.response.AdminUserSummaryResponse;
import org.backend.user.enums.UserRole;
import org.springframework.data.domain.Pageable;

public interface AdminUserManagementService {

    PageResponse<AdminUserSummaryResponse> getUsers(
            String keyword,
            UserRole role,
            Boolean active,
            Boolean emailVerified,
            Pageable pageable);

    PageResponse<AdminUserSummaryResponse> getUsers(String keyword, UserRole role, Boolean active,
            Boolean emailVerified, java.time.Instant createdFrom, java.time.Instant createdTo,
            java.time.Instant lastLoginFrom, java.time.Instant lastLoginTo, Pageable pageable);

    AdminUserDetailResponse getUserById(Long userId);

    AdminUserOverviewResponse getUserOverview(Long userId);

    AdminUserDetailResponse updateUser(Long userId, AdminUpdateUserRequest request);

    AdminUserDetailResponse updateEmailVerification(Long userId, org.backend.user.admin.dto.request.AdminUpdateEmailVerificationRequest request);

    AdminUserDetailResponse updateStatus(Long userId, AdminUpdateUserStatusRequest request);
}
