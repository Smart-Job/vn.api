package org.backend.user.admin.service.impl;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.backend.auth.repository.RefreshTokenRepository;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ForbiddenException;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.common.security.CurrentUserPrincipal;
import org.backend.company.entity.Company;
import org.backend.company.repository.CompanyRepository;
import org.backend.role.entity.Role;
import org.backend.user.admin.dto.request.AdminUpdateUserRequest;
import org.backend.user.admin.dto.request.AdminUpdateUserStatusRequest;
import org.backend.user.admin.dto.response.AdminUserDetailResponse;
import org.backend.user.admin.dto.response.AdminUserSummaryResponse;
import org.backend.user.admin.service.AdminUserManagementService;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AdminUserManagementServiceImpl implements AdminUserManagementService {

    private final UserRepository userRepository;
    private final CompanyRepository companyRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminUserSummaryResponse> getUsers(
            String keyword,
            UserRole role,
            Boolean active,
            Boolean emailVerified,
            Pageable pageable) {
        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;
        Page<AdminUserSummaryResponse> users = userRepository
                .findAll(buildUserSearchSpec(normalizedKeyword, role, active, emailVerified), pageable)
                .map(user -> {
                    Optional<Company> company = companyRepository.findByOwnerId(user.getId());
                    return AdminUserSummaryResponse.from(
                            user,
                            company.map(Company::getId).orElse(null),
                            company.map(Company::getName).orElse(null));
                });

        return PageResponse.from(users);
    }

    @Override
    @Transactional(readOnly = true)
    public AdminUserDetailResponse getUserById(Long userId) {
        User user = getUserWithRoles(userId);
        Optional<Company> company = companyRepository.findByOwnerId(user.getId());
        return AdminUserDetailResponse.from(
                user,
                company.map(Company::getId).orElse(null),
                company.map(Company::getName).orElse(null));
    }

    @Override
    @Transactional
    public AdminUserDetailResponse updateUser(Long userId, AdminUpdateUserRequest request) {
        User user = getUserWithRoles(userId);
        protectSuperAdminTarget(user);

        if (StringUtils.hasText(request.getFullName())) {
            user.setFullName(request.getFullName().trim());
        }
        if (request.getRole() != null) {
            protectSelfSystemRoleChange(user, request.getRole());
            user.setRole(request.getRole());
        }
        if (request.getActive() != null) {
            protectSelfDeactivation(user, request.getActive());
            user.setActive(request.getActive());
            if (!request.getActive()) {
                refreshTokenRepository.revokeActiveTokensByUserId(user.getId(), Instant.now());
            }
        }
        if (request.getEmailVerified() != null) {
            protectSelfEmailUnverify(user, request.getEmailVerified());
            user.setEmailVerified(request.getEmailVerified());
        }

        User savedUser = userRepository.save(user);
        Optional<Company> company = companyRepository.findByOwnerId(savedUser.getId());
        return AdminUserDetailResponse.from(
                savedUser,
                company.map(Company::getId).orElse(null),
                company.map(Company::getName).orElse(null));
    }

    @Override
    @Transactional
    public AdminUserDetailResponse updateStatus(Long userId, AdminUpdateUserStatusRequest request) {
        User user = getUserWithRoles(userId);
        protectSuperAdminTarget(user);
        protectSelfDeactivation(user, request.getActive());

        user.setActive(request.getActive());
        if (!request.getActive()) {
            refreshTokenRepository.revokeActiveTokensByUserId(user.getId(), Instant.now());
        }

        User savedUser = userRepository.save(user);
        Optional<Company> company = companyRepository.findByOwnerId(savedUser.getId());
        return AdminUserDetailResponse.from(
                savedUser,
                company.map(Company::getId).orElse(null),
                company.map(Company::getName).orElse(null));
    }

    private User getUserWithRoles(Long userId) {
        return userRepository.findWithRolesById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.USER_NOT_FOUND));
    }

    private Specification<User> buildUserSearchSpec(String keyword, UserRole role, Boolean active, Boolean emailVerified) {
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

            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private void protectSelfDeactivation(User user, boolean active) {
        if (!active && isCurrentUser(user)) {
            throw new BadRequestException("Không thể khóa chính tài khoản đang đăng nhập");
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
        return user.getRoles() != null
                && user.getRoles().stream().anyMatch(role -> Role.SUPER_ADMIN_NAME.equalsIgnoreCase(role.getName()));
    }
}
