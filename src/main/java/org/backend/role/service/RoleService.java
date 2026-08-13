package org.backend.role.service;

import org.backend.role.dto.request.CreateRoleRequest;
import org.backend.role.dto.request.UpdateRoleRequest;
import org.backend.role.dto.response.RoleResponse;

import java.util.List;
import java.util.Set;

public interface RoleService {

    List<RoleResponse> getAllRoles();

    RoleResponse getRoleById(Long id);

    RoleResponse createRole(CreateRoleRequest request);

    RoleResponse updateRole(Long id, UpdateRoleRequest request);

    void deleteRole(Long id);

    RoleResponse assignPermissions(Long roleId, Set<Long> permissionIds);

    RoleResponse removePermissions(Long roleId, Set<Long> permissionIds);

    void assignRolesToUser(Long userId, Set<Long> roleIds);

    void removeRoleFromUser(Long userId, Long roleId);
}
