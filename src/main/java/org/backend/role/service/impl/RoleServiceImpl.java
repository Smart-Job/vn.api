package org.backend.role.service.impl;

import lombok.RequiredArgsConstructor;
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
import org.backend.role.service.RoleService;
import org.backend.user.entity.User;
import org.backend.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class RoleServiceImpl implements RoleService {

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public List<RoleResponse> getAllRoles() {
        return roleRepository.findAllWithPermissions()
                .stream()
                .map(RoleResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public RoleResponse getRoleById(Long id) {
        return RoleResponse.from(getRoleWithPermissions(id));
    }

    @Override
    @Transactional
    public RoleResponse createRole(CreateRoleRequest request) {
        String name = normalizeName(request.getName());
        if (roleRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException(ErrorMessage.ROLE_ALREADY_EXISTS);
        }

        if (request.isDefaultRole()) {
            roleRepository.clearDefaultRoles();
        }

        Role role = Role.builder()
                .name(name)
                .description(request.getDescription())
                .defaultRole(request.isDefaultRole())
                .permissions(findPermissions(request.getPermissionIds()))
                .build();

        return RoleResponse.from(roleRepository.save(role));
    }

    @Override
    @Transactional
    public RoleResponse updateRole(Long id, UpdateRoleRequest request) {
        Role role = getRoleWithPermissions(id);
        String name = normalizeName(request.getName());

        if (!role.getName().equalsIgnoreCase(name) && roleRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException(ErrorMessage.ROLE_ALREADY_EXISTS);
        }

        if (request.isDefaultRole() && !role.isDefaultRole()) {
            roleRepository.clearDefaultRoles();
        }

        role.setName(name);
        role.setDescription(request.getDescription());
        role.setDefaultRole(request.isDefaultRole());
        role.setPermissions(findPermissions(request.getPermissionIds()));

        return RoleResponse.from(roleRepository.save(role));
    }

    @Override
    @Transactional
    public void deleteRole(Long id) {
        Role role = getRoleWithPermissions(id);
        if (role.isDefaultRole()) {
            throw new BadRequestException(ErrorMessage.ROLE_DEFAULT_DELETE_NOT_ALLOWED);
        }
        if (roleRepository.existsUserByRoleId(id)) {
            throw new BadRequestException(ErrorMessage.ROLE_ASSIGNED_TO_USER);
        }
        roleRepository.delete(role);
    }

    @Override
    @Transactional
    public RoleResponse assignPermissions(Long roleId, Set<Long> permissionIds) {
        Role role = getRoleWithPermissions(roleId);
        role.getPermissions().addAll(findPermissions(permissionIds));
        return RoleResponse.from(roleRepository.save(role));
    }

    @Override
    @Transactional
    public RoleResponse removePermissions(Long roleId, Set<Long> permissionIds) {
        Role role = getRoleWithPermissions(roleId);
        Set<Permission> permissions = findPermissions(permissionIds);
        role.getPermissions().removeAll(permissions);
        return RoleResponse.from(roleRepository.save(role));
    }

    @Override
    @Transactional
    public void assignRolesToUser(Long userId, Set<Long> roleIds) {
        User user = userRepository.findByIdWithRolesAndPermissions(userId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.USER_NOT_FOUND));
        user.getRoles().addAll(new HashSet<>(roleRepository.findAllByIdWithPermissions(roleIds)));
        userRepository.save(user);
    }

    @Override
    @Transactional
    public void removeRoleFromUser(Long userId, Long roleId) {
        User user = userRepository.findByIdWithRolesAndPermissions(userId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.USER_NOT_FOUND));
        Role role = roleRepository.findById(roleId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.ROLE_NOT_FOUND));
        user.getRoles().removeIf(existingRole -> existingRole.getId().equals(role.getId()));
        userRepository.save(user);
    }

    private Role getRoleWithPermissions(Long id) {
        return roleRepository.findByIdWithPermissions(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.ROLE_NOT_FOUND));
    }

    private Set<Permission> findPermissions(Set<Long> permissionIds) {
        if (CollectionUtils.isEmpty(permissionIds)) {
            return new HashSet<>();
        }
        List<Permission> permissions = permissionRepository.findAllById(permissionIds);
        if (permissions.size() != permissionIds.size()) {
            throw new ResourceNotFoundException(ErrorMessage.PERMISSION_NOT_FOUND);
        }
        return new HashSet<>(permissions);
    }

    private String normalizeName(String name) {
        return name.trim();
    }
}




