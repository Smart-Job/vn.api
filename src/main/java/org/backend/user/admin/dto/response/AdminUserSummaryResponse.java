package org.backend.user.admin.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.user.admin.enums.UserAccountStatus;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.admin.service.AdminUserReadToken;

import java.time.Instant;

@Getter
@Builder
public class AdminUserSummaryResponse {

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

    public static AdminUserSummaryResponse from(User user, Long companyId, String companyName) {
        return AdminUserSummaryResponse.builder()
                .id(user.getId())
                .version(AdminUserReadToken.of(user))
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
                .build();
    }
}
