package org.backend.role.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.audit.AdminAuditService;
import java.util.Map;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.permission.entity.Permission;
import org.backend.permission.repository.PermissionRepository;
import org.backend.role.dto.request.CreateRoleRequest;
import org.backend.role.dto.request.UpdateRoleRequest;
import org.backend.role.dto.response.RoleResponse;
import org.backend.role.entity.Role;
import org.backend.role.repository.RoleRepository;
import org.backend.role.permissions.RolePermission;
import org.backend.role.service.AdminAccessPolicy;
import org.backend.role.service.RoleService;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.backend.user.admin.service.AdminUserState;
import org.backend.permission.permissions.UserPermission;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.util.CollectionUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RoleServiceImpl implements RoleService {

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final UserRepository userRepository;
    private final AdminAccessPolicy access;
    private final AdminAuditService audit;
    private final AdminUserState userState;
    private final jakarta.persistence.EntityManager entities;

    @Override
    @Transactional(readOnly = true)
    public List<RoleResponse> getAllRoles() {
        access.requireAdmin(RolePermission.ROLE_READ);
        return roleRepository.findAllWithPermissions()
                .stream()
                .map(this::response)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public RoleResponse getRoleById(Long id) {
        access.requireAdmin(RolePermission.ROLE_READ);
        return response(getRoleWithPermissions(id));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public RoleResponse createRole(CreateRoleRequest request) {
        User actor = access.beginProtectedMutation(RolePermission.ROLE_CREATE);
        String name = normalizeName(request.getName());
        if (isSuperAdminName(name)) {
            throw new BadRequestException(ErrorMessage.ROLE_SYSTEM_MODIFICATION_NOT_ALLOWED);
        }
        if (roleRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException(ErrorMessage.ROLE_ALREADY_EXISTS);
        }

        Set<Permission> permissions = findPermissions(request.getPermissionIds());
        access.requirePermissionScope(actor, permissions);

        if (request.isDefaultRole()) {
            clearDefaultRoles(actor);
        }

        Role role = Role.builder()
                .name(name)
                .description(request.getDescription())
                .defaultRole(request.isDefaultRole())
                .permissions(permissions)
                .build();

        Role saved = roleRepository.save(role);
        audit.record(actor, "ROLE_CREATE", "ROLE", saved.getId(), Map.of(), audit.roleState(saved));
        return mutationResponse(saved);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public RoleResponse updateRole(Long id, UpdateRoleRequest request) {
        User actor = access.beginProtectedMutation(RolePermission.ROLE_UPDATE);
        Role role = getRoleWithPermissions(id);
        access.requireRoleScope(actor, role);
        Map<String, Object> before = audit.roleState(role);
        String name = normalizeName(request.getName());
        if ((access.isSuperAdminRole(role) || isSuperAdminName(name))
                && (!role.getName().equals(name) || request.isDefaultRole())) {
            throw new BadRequestException(ErrorMessage.ROLE_SYSTEM_MODIFICATION_NOT_ALLOWED);
        }

        if (!role.getName().equalsIgnoreCase(name) && roleRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException(ErrorMessage.ROLE_ALREADY_EXISTS);
        }

        Set<Permission> permissions = findPermissions(request.getPermissionIds());
        access.requirePermissionScope(actor, permissions);
        if (access.isSuperAdminRole(role)) access.requireRecoveryPermissions(permissions);

        if (request.getExpectedVersion() == null || request.getExpectedVersion() < 0)
            throw new BadRequestException("expectedVersion is required");
        if (request.getExpectedVersion() != org.backend.role.service.AdminRoleReadToken.of(role))
            throw new ConflictException("Role changed; reload before saving");

        if (request.isDefaultRole() && !role.isDefaultRole()) {
            clearDefaultRoles(actor);
        }

        role.setName(name);
        role.setDescription(request.getDescription());
        role.setDefaultRole(request.isDefaultRole());
        role.setPermissions(permissions);

        Role saved = roleRepository.save(role);
        audit.record(actor, "ROLE_UPDATE", "ROLE", saved.getId(), before, audit.roleState(saved));
        return mutationResponse(saved);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void deleteRole(Long id) {
        User actor = access.beginProtectedMutation(RolePermission.ROLE_DELETE);
        Role role = getRoleWithPermissions(id);
        access.requireRoleScope(actor, role);
        if (access.isSuperAdminRole(role)) {
            throw new BadRequestException(ErrorMessage.ROLE_SYSTEM_MODIFICATION_NOT_ALLOWED);
        }
        if (role.isDefaultRole()) {
            throw new BadRequestException(ErrorMessage.ROLE_DEFAULT_DELETE_NOT_ALLOWED);
        }
        if (roleRepository.existsUserByRoleId(id)) {
            throw new BadRequestException(ErrorMessage.ROLE_ASSIGNED_TO_USER);
        }
        audit.record(actor, "ROLE_DELETE", "ROLE", id, audit.roleState(role), Map.of());
        roleRepository.delete(role);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public RoleResponse assignPermissions(Long roleId, Set<Long> permissionIds) {
        User actor = access.beginProtectedMutation(RolePermission.ROLE_ASSIGN_PERMISSION);
        Role role = getRoleWithPermissions(roleId);
        access.requireRoleScope(actor, role);
        Map<String, Object> before = audit.roleState(role);
        Set<Permission> permissions = findPermissions(permissionIds);
        access.requirePermissionScope(actor, permissions);
        role.getPermissions().addAll(permissions);
        Role saved = roleRepository.save(role);
        audit.record(actor, "ROLE_PERMISSION_ASSIGN", "ROLE", saved.getId(), before, audit.roleState(saved));
        return mutationResponse(saved);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public RoleResponse removePermissions(Long roleId, Set<Long> permissionIds) {
        User actor = access.beginProtectedMutation(RolePermission.ROLE_UNASSIGN_PERMISSION);
        Role role = getRoleWithPermissions(roleId);
        access.requireRoleScope(actor, role);
        Map<String, Object> before = audit.roleState(role);
        Set<Permission> permissions = findPermissions(permissionIds);
        access.requirePermissionScope(actor, permissions);
        if (access.isSuperAdminRole(role)) {
            Set<Permission> remaining = new HashSet<>(role.getPermissions());
            remaining.removeAll(permissions);
            access.requireRecoveryPermissions(remaining);
        }
        role.getPermissions().removeAll(permissions);
        Role saved = roleRepository.save(role);
        audit.record(actor, "ROLE_PERMISSION_REMOVE", "ROLE", saved.getId(), before, audit.roleState(saved));
        return mutationResponse(saved);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void assignRolesToUser(Long userId, Set<Long> roleIds) {
        User actor = access.beginProtectedMutation(UserPermission.INTERNAL_USER_ASSIGN_ROLE);
        validateIds(roleIds, true);
        User user = userRepository.findByIdWithRolesAndPermissions(userId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.USER_NOT_FOUND));
        userState.lock(user);
        if (user.getRole() != UserRole.ADMIN) {
            throw new BadRequestException(ErrorMessage.ROLE_ADMIN_USER_REQUIRED);
        }
        access.requireTargetScope(actor, user);
        Map<String, Object> before = audit.userState(user);
        List<Role> roles = roleRepository.findAllByIdWithPermissions(roleIds);
        if (roles.size() != roleIds.size()) throw new ResourceNotFoundException(ErrorMessage.ROLE_NOT_FOUND);
        roles.forEach(role -> access.requireRoleScope(actor, role));
        user.getRoles().addAll(roles);
        userRepository.saveAndFlush(user);
        userState.refreshAfterWrite(user);
        audit.record(actor, "USER_ROLE_ASSIGN", "USER", userId, before, audit.userState(user));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void removeRoleFromUser(Long userId, Long roleId) {
        User actor = access.beginProtectedMutation(UserPermission.INTERNAL_USER_REMOVE_ROLE);
        User user = userRepository.findByIdWithRolesAndPermissions(userId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.USER_NOT_FOUND));
        userState.lock(user);
        if (user.getRole() != UserRole.ADMIN) throw new BadRequestException(ErrorMessage.ROLE_ADMIN_USER_REQUIRED);
        access.requireTargetScope(actor, user);
        Map<String, Object> before = audit.userState(user);
        Role role = getRoleWithPermissions(roleId);
        access.requireRoleScope(actor, role);
        Set<Role> remaining = user.getRoles().stream().filter(r -> !r.getId().equals(roleId)).collect(Collectors.toSet());
        access.requireRemainingSuperAdmin(user, user.isActive(), user.isEmailVerified(), user.getRole(), remaining);
        user.getRoles().removeIf(existingRole -> existingRole.getId().equals(role.getId()));
        userRepository.saveAndFlush(user);
        userState.refreshAfterWrite(user);
        audit.record(actor, "USER_ROLE_REMOVE", "USER", userId, before, audit.userState(user));
    }

    private void clearDefaultRoles(User actor) {
        var defaults = roleRepository.findAllWithPermissions().stream().filter(Role::isDefaultRole).toList();
        defaults.forEach(role -> access.requireRoleScope(actor, role));
        for (Role previous : defaults) {
            Map<String, Object> before = audit.roleState(previous);
            previous.setDefaultRole(false);
            roleRepository.save(previous);
            audit.record(actor, "ROLE_DEFAULT_CLEARED", "ROLE", previous.getId(), before, audit.roleState(previous));
        }
    }

    private boolean isSuperAdminName(String name) {
        return Role.SUPER_ADMIN_NAME.equalsIgnoreCase(name);
    }

    private Role getRoleWithPermissions(Long id) {
        return roleRepository.findByIdWithPermissions(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.ROLE_NOT_FOUND));
    }

    private Set<Permission> findPermissions(Set<Long> permissionIds) {
        if (CollectionUtils.isEmpty(permissionIds)) {
            return new HashSet<>();
        }
        validateIds(permissionIds, false);
        List<Permission> permissions = permissionRepository.findAllById(permissionIds);
        if (permissions.size() != permissionIds.size()) {
            throw new ResourceNotFoundException(ErrorMessage.PERMISSION_NOT_FOUND);
        }
        return new HashSet<>(permissions);
    }

    private void validateIds(Set<Long> ids, boolean roleIds) {
        if (ids == null || ids.isEmpty() || ids.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new BadRequestException(roleIds ? ErrorMessage.ROLE_IDS_INVALID : ErrorMessage.PERMISSION_IDS_INVALID);
        }
    }

    private String normalizeName(String name) {
        return name.trim();
    }

    private RoleResponse response(Role role) {
        return RoleResponse.from(role, access.systemCode(role));
    }

    private RoleResponse mutationResponse(Role role) {
        roleRepository.flush();
        // Timestamp precision in PostgreSQL may differ from the just-written Java Instant.
        entities.refresh(role);
        return response(role);
    }
}




