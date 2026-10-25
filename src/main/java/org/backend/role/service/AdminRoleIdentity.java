package org.backend.role.service;

import org.backend.common.exception.ForbiddenException;
import org.backend.permission.entity.Permission;
import org.backend.role.entity.Role;
import org.backend.role.enums.SystemRoleCode;
import org.backend.role.repository.RoleRepository;
import org.backend.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Deployment-reviewed role identity. No name or preselected database ID confers trust. */
@Service
public class AdminRoleIdentity {
    static final Set<String> BASE_RECOVERY_PERMISSIONS = Set.of(
            "internal_user_read", "internal_user_update", "internal_user_assign_role", "internal_user_remove_role",
            "role_read", "role_create", "role_update", "role_delete", "role_assign_permission", "role_unassign_permission",
            "permission_read");

    private final RoleRepository roles;
    private final UserRepository users;
    private final String configuredRoleId;

    public AdminRoleIdentity(RoleRepository roles, UserRepository users,
            @Value("${app.admin.super-role-id:${APP_ADMIN_SUPER_ROLE_ID:}}") String configuredRoleId) {
        this.roles = roles;
        this.users = users;
        this.configuredRoleId = configuredRoleId;
    }

    public Optional<Long> reviewedRoleId() {
        if (configuredRoleId == null || configuredRoleId.isBlank()) return Optional.empty();
        try {
            long value = Long.parseLong(configuredRoleId.trim());
            return value > 0 ? Optional.of(value) : Optional.empty();
        } catch (NumberFormatException invalid) {
            return Optional.empty();
        }
    }

    public boolean isSuperAdminRole(Role role) {
        return role != null && reviewedRoleId().filter(id -> id.equals(role.getId())).isPresent();
    }

    public SystemRoleCode systemCode(Role role) {
        if (!isSuperAdminRole(role)) return null;
        try {
            requireValidDeployment();
            return SystemRoleCode.SUPER_ADMIN;
        } catch (ForbiddenException unconfigured) {
            return null;
        }
    }

    public Role requireBootstrapRole() {
        Long id = reviewedRoleId().orElseThrow(this::configurationRequired);
        Role role = roles.findByIdWithPermissions(id).orElseThrow(this::configurationRequired);
        Set<String> permissions = role.getPermissions().stream().map(Permission::getName).collect(Collectors.toSet());
        if (role.isDefaultRole() || !permissions.containsAll(BASE_RECOVERY_PERMISSIONS)) throw configurationRequired();
        return role;
    }

    /** Called under the shared mutation lock, against current existing RBAC data. */
    public long requireValidDeployment() {
        Role role = requireBootstrapRole();
        if (users.countAvailableAdminsByRoleId(role.getId(), -1L) == 0
                || users.countNonAdminHoldersByRoleId(role.getId()) > 0) throw configurationRequired();
        return role.getId();
    }

    private ForbiddenException configurationRequired() {
        return new ForbiddenException("Admin mutations require APP_ADMIN_SUPER_ROLE_ID to identify a reviewed, non-default role with recovery permissions and an available Admin holder");
    }
}
