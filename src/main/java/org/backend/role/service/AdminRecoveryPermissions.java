package org.backend.role.service;

import java.util.Set;

/** Permissions required to recover account and role access through Admin APIs. */
final class AdminRecoveryPermissions {
    static final Set<String> REQUIRED = Set.of(
            "internal_user_read", "internal_user_update", "internal_user_status_update",
            "internal_user_assign_role", "internal_user_remove_role",
            "role_read", "role_create", "role_update", "role_delete",
            "role_assign_permission", "role_unassign_permission", "permission_read");

    private AdminRecoveryPermissions() { }
}
