package org.backend.lookup.permissions;

import lombok.Getter;
import org.backend.permission.permissions.AppPermission;

@Getter
public enum LookupPermission implements AppPermission {
    LOOKUP_ADMIN_READ("lookup_admin_read"),
    LOOKUP_ADMIN_MANAGE("lookup_admin_manage");

    private final String value;
    LookupPermission(String value) { this.value = value; }
}
