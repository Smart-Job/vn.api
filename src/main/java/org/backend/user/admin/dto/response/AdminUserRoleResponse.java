package org.backend.user.admin.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.role.entity.Role;

@Getter
@Builder
public class AdminUserRoleResponse {

    private Long id;
    private String name;
    private String description;
    private boolean defaultRole;

    public static AdminUserRoleResponse from(Role role) {
        return AdminUserRoleResponse.builder()
                .id(role.getId())
                .name(role.getName())
                .description(role.getDescription())
                .defaultRole(role.isDefaultRole())
                .build();
    }
}
