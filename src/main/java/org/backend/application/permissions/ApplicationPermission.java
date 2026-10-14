package org.backend.application.permissions;

import lombok.Getter;
import org.backend.permission.permissions.AppPermission;

@Getter
public enum ApplicationPermission implements AppPermission {
    APPLICATION_ADMIN_READ("application_admin_read");

    private final String value;

    ApplicationPermission(String value) {
        this.value = value;
    }
}
