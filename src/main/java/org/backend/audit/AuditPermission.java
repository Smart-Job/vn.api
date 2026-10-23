package org.backend.audit;

import org.backend.permission.permissions.AppPermission;

public enum AuditPermission implements AppPermission {
    AUDIT_READ;
    public String getValue() { return "admin_audit_read"; }
}
