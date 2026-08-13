package org.backend.role.permissions;

import lombok.Getter;
import org.backend.permission.permissions.AppPermission;

@Getter
public enum RolePermission implements AppPermission {
    ROLE_READ("role_read"),
    ROLE_CREATE("role_create"),
    ROLE_UPDATE("role_update"),
    ROLE_DELETE("role_delete"),
    ROLE_ASSIGN_PERMISSION("role_assign_permission"),
    ROLE_UNASSIGN_PERMISSION("role_unassign_permission");

    private final String value;

    RolePermission(String value) {
        this.value = value;
    }
}
