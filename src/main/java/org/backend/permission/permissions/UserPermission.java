package org.backend.permission.permissions;

import lombok.Getter;

@Getter
public enum UserPermission implements AppPermission {
    USER_READ("user_read"),
    USER_CREATE("user_create"),
    USER_UPDATE("user_update"),
    USER_DELETE("user_delete"),
    INTERNAL_USER_READ("internal_user_read"),
    INTERNAL_USER_CREATE("internal_user_create"),
    INTERNAL_USER_UPDATE("internal_user_update"),
    INTERNAL_USER_STATUS_UPDATE("internal_user_status_update"),
    INTERNAL_USER_STATUS_HISTORY_READ("internal_user_status_history_read"),
    INTERNAL_USER_EMAIL_UPDATE("internal_user_email_verification_update"),
    INTERNAL_USER_DELETE("internal_user_delete"),
    INTERNAL_USER_ASSIGN_ROLE("internal_user_assign_role"),
    INTERNAL_USER_REMOVE_ROLE("internal_user_remove_role");

    private final String value;

    UserPermission(String value) {
        this.value = value;
    }
}
