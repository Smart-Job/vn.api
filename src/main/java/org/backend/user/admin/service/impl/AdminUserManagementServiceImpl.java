package org.backend.user.admin.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.auth.repository.RefreshTokenRepository;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ForbiddenException;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.common.security.CurrentUserPrincipal;
import org.backend.role.entity.Role;
import org.backend.role.repository.RoleRepository;
import org.backend.user.admin.dto.request.AdminReplaceUserRolesRequest;
import org.backend.user.admin.dto.request.AdminUpdateEmailVerificationRequest;
import org.backend.user.admin.dto.request.AdminUpdateUserProfileRequest;
import org.backend.user.admin.dto.request.AdminUpdateUserStatusRequest;
import org.backend.user.admin.dto.response.AdminUserDetailResponse;
import org.backend.user.admin.dto.response.AdminUserSummaryResponse;
import org.backend.user.admin.enums.UserAccountStatus;
import org.backend.user.admin.service.AdminUserManagementService;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AdminUserManagementServiceImpl implements AdminUserManagementService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminUserSummaryResponse> getUsers(
            String keyword,
            UserRole role,
            UserAccountStatus status,
            Boolean emailVerified,
            Instant createdFrom,
            Instant createdTo,
            Instant lastLoginFrom,
            Instant lastLoginTo,
        Pageable pageable) {
        AccountStatusFilter statusFilter = AccountStatusFilter.from(status);
        Boolean verifiedFilter = statusFilter.emailVerified() != null ? statusFilter.emailVerified() : emailVerified;
        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;

        Page<AdminUserSummaryResponse> users = userRepository
                .findAll(
                        buildUserSearchSpec(
                                normalizedKeyword,
                                role,
                                statusFilter.active(),
                                verifiedFilter,
                                createdFrom,
                                createdTo,
                                lastLoginFrom,
                                lastLoginTo),
                        pageable)
                .map(AdminUserSummaryResponse::from);

        return PageResponse.from(users);
    }

    @Override
    @Transactional(readOnly = true)
    public AdminUserDetailResponse getUserById(Long userId) {
        return AdminUserDetailResponse.from(getUserWithRoles(userId));
    }

    @Override
    @Transactional
    public AdminUserDetailResponse updateProfile(Long userId, AdminUpdateUserProfileRequest request) {
        User user = getUserWithRoles(userId);
        protectSelfSystemRoleChange(user, request.getRole());
        protectSuperAdminTarget(user);

        user.setFullName(request.getFullName().trim());
        user.setRole(request.getRole());

        return AdminUserDetailResponse.from(userRepository.save(user));
    }

    @Override
    @Transactional
    public AdminUserDetailResponse updateStatus(Long userId, AdminUpdateUserStatusRequest request) {
        User user = getUserWithRoles(userId);
        protectSelfDeactivation(user, request.getStatus());
        protectSuperAdminTarget(user);

        applyStatus(user, request.getStatus());
        if (!user.isActive()) {
            refreshTokenRepository.revokeActiveTokensByUserId(user.getId(), Instant.now());
        }

        return AdminUserDetailResponse.from(userRepository.save(user));
    }

    @Override
    @Transactional
    public AdminUserDetailResponse updateEmailVerification(Long userId, AdminUpdateEmailVerificationRequest request) {
        User user = getUserWithRoles(userId);
        protectSelfEmailUnverify(user, request.getEmailVerified());
        protectSuperAdminTarget(user);

        user.setEmailVerified(request.getEmailVerified());

        return AdminUserDetailResponse.from(userRepository.save(user));
    }

    @Override
    @Transactional
    public AdminUserDetailResponse replaceRoles(Long userId, AdminReplaceUserRolesRequest request) {
        User user = getUserWithRoles(userId);
        Set<Role> roles = findRoles(request.getRoleIds());

        protectSelfRoleLockout(user, roles);
        protectSuperAdminRoleChange(user, roles);

        user.setRoles(roles);
        return AdminUserDetailResponse.from(userRepository.save(user));
    }

    @Override
    @Transactional
    public int revokeSessions(Long userId) {
        User user = getUserWithRoles(userId);
        protectSuperAdminTarget(user);

        return refreshTokenRepository.revokeActiveTokensByUserId(user.getId(), Instant.now());
    }

    @Override
    @Transactional
    public void softDeleteUser(Long userId) {
        User user = getUserWithRoles(userId);
        protectSelfDelete(user);
        protectSuperAdminTarget(user);

        refreshTokenRepository.revokeActiveTokensByUserId(user.getId(), Instant.now());
        userRepository.delete(user);
    }

    private User getUserWithRoles(Long userId) {
        return userRepository.findWithRolesById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
    }

    private Specification<User> buildUserSearchSpec(
            String keyword,
            UserRole role,
            Boolean active,
            Boolean emailVerified,
            Instant createdFrom,
            Instant createdTo,
            Instant lastLoginFrom,
            Instant lastLoginTo) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.toLowerCase() + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("email")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("fullName")), pattern)));
            }
            if (role != null) {
                predicates.add(criteriaBuilder.equal(root.get("role"), role));
            }
            if (active != null) {
                predicates.add(criteriaBuilder.equal(root.get("active"), active));
            }
            if (emailVerified != null) {
                predicates.add(criteriaBuilder.equal(root.get("emailVerified"), emailVerified));
            }
            if (createdFrom != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.<Instant>get("createdAt"), createdFrom));
            }
            if (createdTo != null) {
                predicates.add(criteriaBuilder.lessThanOrEqualTo(root.<Instant>get("createdAt"), createdTo));
            }
            if (lastLoginFrom != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.<Instant>get("lastLoginAt"), lastLoginFrom));
            }
            if (lastLoginTo != null) {
                predicates.add(criteriaBuilder.lessThanOrEqualTo(root.<Instant>get("lastLoginAt"), lastLoginTo));
            }

            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Set<Role> findRoles(Set<Long> roleIds) {
        if (CollectionUtils.isEmpty(roleIds)) {
            return new HashSet<>();
        }

        List<Role> roles = roleRepository.findAllById(roleIds);
        if (roles.size() != roleIds.size()) {
            throw new ResourceNotFoundException("Không tìm thấy vai trò");
        }

        return new HashSet<>(roles);
    }

    private void applyStatus(User user, UserAccountStatus status) {
        switch (status) {
            case ACTIVE -> {
                user.setActive(true);
                user.setEmailVerified(true);
            }
            case INACTIVE -> user.setActive(false);
            case PENDING_VERIFICATION -> {
                user.setActive(true);
                user.setEmailVerified(false);
            }
        }
    }

    private void protectSelfDeactivation(User user, UserAccountStatus status) {
        if (status != UserAccountStatus.ACTIVE && isCurrentUser(user)) {
            throw new BadRequestException("Không thể khóa hoặc vô hiệu hóa chính tài khoản đang đăng nhập");
        }
    }

    private void protectSelfDelete(User user) {
        if (isCurrentUser(user)) {
            throw new BadRequestException("Không thể xóa chính tài khoản đang đăng nhập");
        }
    }

    private void protectSelfRoleLockout(User user, Set<Role> newRoles) {
        if (isCurrentUser(user) && newRoles.isEmpty()) {
            throw new BadRequestException("Không thể gỡ toàn bộ vai trò của chính tài khoản đang đăng nhập");
        }
    }

    private void protectSelfSystemRoleChange(User user, UserRole newRole) {
        if (isCurrentUser(user) && user.getRole() != newRole) {
            throw new BadRequestException("Không thể tự thay đổi vai trò hệ thống của chính tài khoản đang đăng nhập");
        }
    }

    private void protectSelfEmailUnverify(User user, boolean emailVerified) {
        if (!emailVerified && isCurrentUser(user)) {
            throw new BadRequestException("Không thể tự bỏ xác thực email của chính tài khoản đang đăng nhập");
        }
    }

    private void protectSuperAdminTarget(User targetUser) {
        if (hasSuperAdminRole(targetUser) && !currentUserHasSuperAdminRole()) {
            throw new ForbiddenException("Chỉ Super Admin được thao tác trên tài khoản Super Admin");
        }
    }

    private void protectSuperAdminRoleChange(User targetUser, Set<Role> newRoles) {
        boolean touchesSuperAdmin = hasSuperAdminRole(targetUser) || containsSuperAdminRole(newRoles);
        if (touchesSuperAdmin && !currentUserHasSuperAdminRole()) {
            throw new ForbiddenException("Chỉ Super Admin được gán hoặc gỡ vai trò Super Admin");
        }
    }

    private boolean isCurrentUser(User user) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.getPrincipal() instanceof CurrentUserPrincipal principal
                && user.getId().equals(principal.id());
    }

    private boolean currentUserHasSuperAdminRole() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof CurrentUserPrincipal principal)) {
            return false;
        }

        return userRepository.findWithRolesById(principal.id())
                .map(this::hasSuperAdminRole)
                .orElse(false);
    }

    private boolean hasSuperAdminRole(User user) {
        return user.getRoles() != null && containsSuperAdminRole(user.getRoles());
    }

    private boolean containsSuperAdminRole(Set<Role> roles) {
        return roles.stream().anyMatch(role -> Role.SUPER_ADMIN_NAME.equalsIgnoreCase(role.getName()));
    }

    private record AccountStatusFilter(Boolean active, Boolean emailVerified) {

        private static AccountStatusFilter from(UserAccountStatus status) {
            if (status == null) {
                return new AccountStatusFilter(null, null);
            }

            return switch (status) {
                case ACTIVE -> new AccountStatusFilter(true, true);
                case INACTIVE -> new AccountStatusFilter(false, null);
                case PENDING_VERIFICATION -> new AccountStatusFilter(true, false);
            };
        }
    }
}
