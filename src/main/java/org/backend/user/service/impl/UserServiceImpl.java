package org.backend.user.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.UnauthorizedException;
import org.backend.common.security.CurrentUserPrincipal;
import org.backend.permission.entity.Permission;
import org.backend.permission.repository.PermissionRepository;
import org.backend.role.entity.Role;
import org.backend.role.repository.RoleRepository;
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
import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final AdminSeedProperties adminSeedProperties;
    private final UserRepository userRepository;
    private final UserSettingRepository userSettingRepository;
    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void seedAdminAccount() {
        if (!adminSeedProperties.isEnabled()) {
            return;
        }

        if (!adminSeedProperties.hasRequiredInfo()) {
            log.warn("Admin seed is enabled but ADMIN_EMAIL or ADMIN_PASSWORD is missing.");
            return;
        }

        Role superAdminRole = createOrUpdateSuperAdminRole();
        String email = adminSeedProperties.getEmail().trim().toLowerCase();
        User existingAdmin = userRepository.findByEmailIgnoreCaseWithRolesAndPermissions(email, UserRole.ADMIN).orElse(null);
        if (existingAdmin != null) {
            existingAdmin.getRoles().add(superAdminRole);
            userRepository.save(existingAdmin);
            createDefaultUserSetting(existingAdmin);
            log.info("Admin account already exists: {}", email);
            return;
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

    private void createDefaultUserSetting(User user) {
        if (userSettingRepository.existsByUserId(user.getId())) {
            return;
        }

        userSettingRepository.save(UserSetting.builder()
                .user(user)
                .build());
    }

    private Role createOrUpdateSuperAdminRole() {
        List<Permission> permissions = permissionRepository.findAll();
        Role role = roleRepository.findByNameIgnoreCase(Role.SUPER_ADMIN_NAME)
                .orElseGet(() -> Role.builder()
                        .name(Role.SUPER_ADMIN_NAME)
                        .description("Vai trò quản trị cao nhất có toàn bộ quyền")
                        .defaultRole(false)
                        .build());

        role.setPermissions(new HashSet<>(permissions));
        return roleRepository.save(role);
    }
}
