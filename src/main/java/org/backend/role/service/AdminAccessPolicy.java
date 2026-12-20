package org.backend.role.service;

import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ForbiddenException;
import org.backend.permission.entity.Permission;
import org.backend.permission.permissions.AppPermission;
import org.backend.role.entity.Role;
import org.backend.role.enums.SystemRoleCode;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.backend.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AdminAccessPolicy {
    /** Keep enough real permissions to restore account/role access through the published APIs. */
    public static final Set<String> RECOVERY_PERMISSIONS = AdminRecoveryPermissions.REQUIRED;

    private final AdminMutationLock mutationLock;
    private final UserService userService;
    private final UserRepository userRepository;
    private final AdminRoleIdentity roleIdentity;

    public AdminAccessPolicy(
            AdminMutationLock mutationLock,
            UserService userService,
            UserRepository userRepository,
            AdminRoleIdentity roleIdentity) {
        this.mutationLock = mutationLock;
        this.userService = userService;
        this.userRepository = userRepository;
        this.roleIdentity = roleIdentity;
    }

    /**
     * Start an ordinary Admin-domain mutation. These operations are authorized by their own
     * permission and must not depend on Super Admin recovery-role configuration.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public User beginMutation(AppPermission requiredPermission) {
        return requireAdmin(requiredPermission);
    }

    /**
     * Start a mutation that can change Admin accounts or RBAC and therefore must preserve
     * the reviewed recovery Admin. Keep the global lock limited to those security-sensitive writes.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public User beginProtectedMutation(AppPermission requiredPermission) {
        mutationLock.acquire();
        roleIdentity.requireValidDeployment();
        return requireAdmin(requiredPermission);
    }

    // Serialize with role mutations and reload the actor before deciding scope on the locked target.
    @Transactional(propagation = Propagation.MANDATORY)
    public User beginStatusMutation(AppPermission requiredPermission) {
        mutationLock.acquire();
        return requireAdmin(requiredPermission);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void requireStatusTargetScope(User actor, User target) {
        // Only ordinary accounts without RBAC assignments are independent of the recovery role.
        if ((target.getRole() != UserRole.JOB_SEEKER && target.getRole() != UserRole.EMPLOYER)
                || !target.getRoles().isEmpty()) {
            roleIdentity.requireValidDeployment();
        }
        requireTargetScope(actor, target);
    }

    public User requireAdmin(AppPermission requiredPermission) {
        User actor = userService.getCurrentUserLogin();
        if (actor.getRole() != UserRole.ADMIN || !actor.isActive() || !actor.isEmailVerified()
                || !permissionNames(actor).contains(requiredPermission.getValue())) {
            throw new ForbiddenException(ErrorMessage.COMMON_FORBIDDEN);
        }
        return actor;
    }

    public boolean isSuperAdmin(User user) {
        return user.getRoles() != null && user.getRoles().stream().anyMatch(this::isSuperAdminRole);
    }

    public boolean isSuperAdminRole(Role role) {
        return roleIdentity.isSuperAdminRole(role);
    }

    public SystemRoleCode systemCode(Role role) {
        return roleIdentity.systemCode(role);
    }

    public Set<String> permissionNames(User user) {
        return user.getRoles().stream().flatMap(role -> role.getPermissions().stream())
                .map(Permission::getName).collect(Collectors.toSet());
    }

    public void requireRoleScope(User actor, Role role) {
        if (isSuperAdminRole(role) && !isSuperAdmin(actor)) {
            throw new ForbiddenException(ErrorMessage.ROLE_PRIVILEGE_ESCALATION_NOT_ALLOWED);
        }
        requirePermissionScope(actor, role.getPermissions());
    }

    public void requirePermissionScope(User actor, Set<Permission> permissions) {
        if (isSuperAdmin(actor)) return;
        Set<String> allowed = permissionNames(actor);
        if (permissions.stream().map(Permission::getName).anyMatch(name -> !allowed.contains(name))) {
            throw new ForbiddenException(ErrorMessage.ROLE_PRIVILEGE_ESCALATION_NOT_ALLOWED);
        }
    }

    public void requireTargetScope(User actor, User target) {
        target.getRoles().forEach(role -> requireRoleScope(actor, role));
    }

    public void requireRecoveryPermissions(Set<Permission> permissions) {
        if (!permissions.stream().map(Permission::getName).collect(Collectors.toSet()).containsAll(RECOVERY_PERMISSIONS)) {
            throw new ConflictException(ErrorMessage.ROLE_SUPER_ADMIN_RECOVERY_REQUIRED);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void requireRemainingSuperAdmin(User target, boolean nextActive, boolean nextVerified,
                                          UserRole nextActor, Set<Role> nextRoles) {
        boolean available = target.getRole() == UserRole.ADMIN && target.isActive() && target.isEmailVerified() && isSuperAdmin(target);
        boolean remains = nextActor == UserRole.ADMIN && nextActive && nextVerified
                && nextRoles.stream().anyMatch(this::isSuperAdminRole);
        if (available && !remains
                && userRepository.countAvailableAdminsByRoleId(roleIdentity.reviewedRoleId().orElseThrow(), target.getId()) == 0) {
            throw new ConflictException(ErrorMessage.ROLE_LAST_SUPER_ADMIN_REQUIRED);
        }
    }
}
