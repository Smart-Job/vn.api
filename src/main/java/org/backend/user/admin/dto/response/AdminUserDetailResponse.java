package org.backend.user.admin.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.user.admin.enums.UserAccountStatus;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;

import java.time.Instant;
import java.util.Set;
import java.util.stream.Collectors;

@Getter
@Builder
public class AdminUserDetailResponse {

    private Long id;
    private long version;
    private String email;
    private String fullName;
    private UserRole role;
    private UserAccountStatus status;
    private boolean active;
    private boolean emailVerified;
    private Instant lastLoginAt;
    private Long companyId;
    private String companyName;
    private Instant createdAt;
    private Instant updatedAt;
    private Set<AdminUserRoleResponse> roles;

    public static AdminUserDetailResponse from(User user, Long companyId, String companyName) {
        Set<AdminUserRoleResponse> roles = user.getRoles() == null
                ? Set.of()
                : user.getRoles().stream()
                        .map(AdminUserRoleResponse::from)
                        .collect(Collectors.toSet());

        return AdminUserDetailResponse.builder()
                .id(user.getId())
                .version(user.getVersion())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .role(user.getRole())
                .status(UserAccountStatus.from(user))
                .active(user.isActive())
                .emailVerified(user.isEmailVerified())
                .lastLoginAt(user.getLastLoginAt())
                .companyId(companyId)
                .companyName(companyName)
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getLastModifiedAt())
                .roles(roles)
                .build();
    }
}
