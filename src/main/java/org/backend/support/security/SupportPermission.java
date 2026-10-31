package org.backend.support.security;

import org.backend.permission.permissions.AppPermission;

/** Declaration only: no role assignment or shared seeder change. */
public enum SupportPermission implements AppPermission {
    READ("support_read"), REPLY("support_reply"), MANAGE("support_manage");
    private final String value;
    SupportPermission(String value) { this.value = value; }
    public String getValue() { return value; }
}
