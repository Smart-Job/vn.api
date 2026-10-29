package org.backend.user.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.UnauthorizedException;
import org.backend.common.security.CurrentUserPrincipal;
import org.backend.role.entity.Role;
import org.backend.role.repository.RoleRepository;
import org.backend.role.service.AdminMutationLock;
import org.backend.role.service.AdminRoleIdentity;
import org.backend.permission.repository.PermissionRepository;
import org.backend.user.config.AdminSeedProperties;
import org.backend.user.entity.User;
import org.backend.user.entity.UserSetting;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.backend.user.repository.UserSettingRepository;
import org.backend.user.service.UserService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final AdminSeedProperties adminSeedProperties;
    private final UserRepository userRepository;
    private final UserSettingRepository userSettingRepository;
    private final RoleRepository roleRepository;
    private final AdminMutationLock mutationLock;
    private final PasswordEncoder passwordEncoder;
    private final AdminRoleIdentity adminRoleIdentity;
    private final PermissionRepository permissionRepository;

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void seedAdminAccount() {
        if (!adminSeedProperties.isEnabled()) {
            return;
        }

        if (!adminSeedProperties.hasRequiredInfo()) {
            log.warn("Admin seed is enabled but ADMIN_EMAIL or ADMIN_PASSWORD is missing.");
            return;
        }

        mutationLock.acquire();
        String email = adminSeedProperties.getEmail().trim().toLowerCase();
        User existingAdmin = userRepository.findByEmailIgnoreCaseWithRolesAndPermissions(email, UserRole.ADMIN).orElse(null);
        if (existingAdmin != null) {
            createDefaultUserSetting(existingAdmin);
            log.info("Admin seed account already exists; its privileges, password and status are preserved.");
            return;
        }
        if (userRepository.existsByRole(UserRole.ADMIN)) {
            log.info("Admin accounts already exist; initial Admin bootstrap is skipped.");
            return;
        }

        Role superAdminRole;
        if (adminRoleIdentity.reviewedRoleId().isPresent()) {
            superAdminRole = adminRoleIdentity.requireBootstrapRole();
        } else {
            if (roleRepository.existsByNameIgnoreCase(Role.SUPER_ADMIN_NAME)) {
                log.warn("Initial Admin bootstrap requires review of the existing role and APP_ADMIN_SUPER_ROLE_ID; no role was adopted by name.");
                return;
            }
            superAdminRole = roleRepository.saveAndFlush(Role.builder().name(Role.SUPER_ADMIN_NAME)
                    .description("Initial Admin bootstrap role; deployment must review and configure its ID")
                    .defaultRole(false).permissions(new HashSet<>(permissionRepository.findAll())).build());
            log.info("Initial Admin role created with ID {}. Review it and set APP_ADMIN_SUPER_ROLE_ID to enable Admin mutations.", superAdminRole.getId());
        }

        String fullName = StringUtils.hasText(adminSeedProperties.getFullName())
                ? adminSeedProperties.getFullName().trim()
                : "Smart Job Admin";

        User admin = User.builder()
                .email(email)
                .password(passwordEncoder.encode(adminSeedProperties.getPassword()))
                .fullName(fullName)
                .role(UserRole.ADMIN)
                .active(true)
                .emailVerified(true)
                .roles(new HashSet<>(List.of(superAdminRole)))
                .build();

        userRepository.save(admin);
        createDefaultUserSetting(admin);
        log.info("Admin account created: {}", email);
    }

    @Override
    @Transactional(readOnly = true)
    public User getCurrentUserLogin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof CurrentUserPrincipal principal)) {
            throw new UnauthorizedException(ErrorMessage.COMMON_UNAUTHORIZED);
        }

        return userRepository.findByIdWithRolesAndPermissions(principal.id())
                .orElseThrow(() -> new UnauthorizedException(ErrorMessage.COMMON_UNAUTHORIZED));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<User> findCurrentUserLogin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof CurrentUserPrincipal principal)) {
            return Optional.empty();
        }
        return userRepository.findByIdWithRolesAndPermissions(principal.id());
    }

    private void createDefaultUserSetting(User user) {
        if (userSettingRepository.existsByUserId(user.getId())) {
            return;
        }

        userSettingRepository.save(UserSetting.builder()
                .user(user)
                .build());
    }

}
