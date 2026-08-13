package org.backend.permission.permissions;

import lombok.Getter;

@Getter
public enum PermissionPermission implements AppPermission {
    PERMISSION_READ("permission_read");

    private final String value;

    PermissionPermission(String value) {
        this.value = value;
    }
}
