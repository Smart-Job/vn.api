package org.backend.user.admin.enums;

import org.backend.user.entity.User;

public enum UserAccountStatus {
    ACTIVE,
    INACTIVE,
    PENDING_VERIFICATION;

    public static UserAccountStatus from(User user) {
        if (!user.isActive()) {
            return INACTIVE;
        }
        if (!user.isEmailVerified()) {
            return PENDING_VERIFICATION;
        }
        return ACTIVE;
    }
}
