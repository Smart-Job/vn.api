package org.backend.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.role.service.RoleService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/users")
@Tag(name = "[Admin] [User Role] APIs", description = "Admin user role assignment endpoints")
public class AdminUserRoleController {

    private final RoleService roleService;

    @Operation(summary = "Assign roles to user", description = "Assign a list of roles to an internal/admin user")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Roles assigned successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "User or role not found")
    })
    @PostMapping("/{userId}/roles")
    @PreAuthorize("hasAuthority('internal_user_assign_role')")
    public ResponseEntity<ApiResponse<Void>> assignRolesToUser(
            @PathVariable Long userId,
            @RequestBody Set<Long> roleIds) {
        roleService.assignRolesToUser(userId, roleIds);
        return ResponseEntity.ok(ApiResponse.successVoid("Gán vai trò cho người dùng thành công"));
    }

    @Operation(summary = "Remove role from user", description = "Remove a specific role from an internal/admin user")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Role removed successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "User or role not found")
    })
    @DeleteMapping("/{userId}/roles/{roleId}")
    @PreAuthorize("hasAuthority('internal_user_remove_role')")
    public ResponseEntity<ApiResponse<Void>> removeRoleFromUser(
            @PathVariable Long userId,
            @PathVariable Long roleId) {
        roleService.removeRoleFromUser(userId, roleId);
        return ResponseEntity.ok(ApiResponse.successVoid("Bỏ vai trò khỏi người dùng thành công"));
    }
}
