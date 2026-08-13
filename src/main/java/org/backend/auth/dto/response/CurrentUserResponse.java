package org.backend.auth.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;

import java.util.Set;
import java.util.stream.Collectors;

@Getter
@Builder
public class CurrentUserResponse {

    private Long id;
    private String email;
    private String fullName;
    private UserRole role;
    private Set<String> roleNames;
    private Set<String> permissions;
    private boolean active;
    private boolean emailVerified;

    public static CurrentUserResponse from(User user) {
        Set<String> roleNames = user.getRoles() == null
                ? Set.of()
                : user.getRoles().stream()
                        .map(org.backend.role.entity.Role::getName)
                        .collect(Collectors.toSet());

        Set<String> permissions = user.getRoles() == null
                ? Set.of()
                : user.getRoles().stream()
                        .flatMap(role -> role.getPermissions().stream())
                        .map(org.backend.permission.entity.Permission::getName)
                        .collect(Collectors.toSet());

        return CurrentUserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .role(user.getRole())
                .roleNames(roleNames)
                .permissions(permissions)
                .active(user.isActive())
                .emailVerified(user.isEmailVerified())
                .build();
    }
}
