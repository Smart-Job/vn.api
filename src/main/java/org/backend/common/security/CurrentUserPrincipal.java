package org.backend.common.security;

import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;

public record CurrentUserPrincipal(
        Long id,
        String email,
        String fullName,
        UserRole role,
        boolean active) {

    public static CurrentUserPrincipal from(User user) {
        return new CurrentUserPrincipal(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                user.isActive());
    }
}
