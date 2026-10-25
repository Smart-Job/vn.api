package org.backend.user.admin.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.role.entity.Role;
import org.backend.role.enums.SystemRoleCode;

@Getter
@Builder
public class AdminUserRoleResponse {

    private Long id;
    private String name;
    private SystemRoleCode systemCode;
    private String description;
    private boolean defaultRole;

    public static AdminUserRoleResponse from(Role role, SystemRoleCode systemCode) {
        return AdminUserRoleResponse.builder()
                .id(role.getId())
                .name(role.getName())
                .systemCode(systemCode)
                .description(role.getDescription())
                .defaultRole(role.isDefaultRole())
                .build();
    }
}
