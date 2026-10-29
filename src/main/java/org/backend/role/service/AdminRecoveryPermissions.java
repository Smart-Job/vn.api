package org.backend.role.service;

import java.util.Set;

/** Recovery through the remaining account lock/unlock API; RBAC is provisioned outside the portal. */
final class AdminRecoveryPermissions {
    static final Set<String> REQUIRED = Set.of(
            "internal_user_read", "internal_user_status_update");

    private AdminRecoveryPermissions() { }
}
