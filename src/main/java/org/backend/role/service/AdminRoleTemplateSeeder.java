package org.backend.role.service;

import lombok.RequiredArgsConstructor;
import org.backend.permission.entity.Permission;
import org.backend.permission.repository.PermissionRepository;
import org.backend.role.entity.Role;
import org.backend.role.enums.SystemRoleCode;
import org.backend.role.repository.RoleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminRoleTemplateSeeder {
    private final AdminMutationLock lock;
    private final RoleRepository roles;
    private final PermissionRepository permissions;

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void seedRoles() {
        lock.acquire();
        Set<Permission> catalog = new HashSet<>(permissions.findAll());
        Set<String> names = catalog.stream().map(Permission::getName).collect(Collectors.toSet());
        if (!names.containsAll(AdminAccessPolicy.RECOVERY_PERMISSIONS)) {
            throw new IllegalStateException("Seed the Admin recovery permissions before system roles");
        }
        Role superAdmin = createIfMissing(SystemRoleCode.SUPER_ADMIN, Role.SUPER_ADMIN_NAME, catalog);
        if (superAdmin.isDefaultRole() || !superAdmin.getPermissions().stream().map(Permission::getName)
                .collect(Collectors.toSet()).containsAll(AdminAccessPolicy.RECOVERY_PERMISSIONS)) {
            throw new IllegalStateException("Super Admin requires recovery permissions and must not be the default role");
        }
        createIfMissing(SystemRoleCode.OPERATIONS, "SmartJob Operations", subset(catalog, Set.of(
                "internal_user_read", "internal_user_update", "internal_user_status_update", "company_verification_read", "company_verification_review", "post_admin_read")));
        createIfMissing(SystemRoleCode.READ_ONLY, "SmartJob Read Only", subset(catalog, Set.of("internal_user_read", "post_admin_read")));
    }

    private Role createIfMissing(SystemRoleCode code, String name, Set<Permission> selected) {
        return roles.findBySystemCode(code).orElseGet(() -> {
            if (roles.existsByNameIgnoreCase(name)) {
                throw new IllegalStateException("System role label is already used without its trusted code; review migration mapping: " + code);
            }
            return roles.save(Role.builder().name(name).systemCode(code).defaultRole(false)
                    .description("SmartJob system role template: " + code).permissions(new HashSet<>(selected)).build());
        });
    }

    private Set<Permission> subset(Set<Permission> catalog, Set<String> selected) {
        Set<Permission> result = catalog.stream().filter(p -> selected.contains(p.getName())).collect(Collectors.toSet());
        if (result.size() != selected.size()) throw new IllegalStateException("Missing permissions for Admin role template");
        return result;
    }
}
