package org.backend.role.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.permission.dto.response.PermissionResponse;
import org.backend.role.entity.Role;
import org.backend.role.enums.SystemRoleCode;

import java.time.Instant;
import java.util.Set;
import java.util.stream.Collectors;

@Getter
@Builder
public class RoleResponse {

    private Long id;
    private String name;
    private SystemRoleCode systemCode;
    private String description;
    private boolean defaultRole;
    private Instant createdAt;
    private Instant updatedAt;
    private Set<PermissionResponse> permissions;

    public static RoleResponse from(Role role) {
        Set<PermissionResponse> permissions = role.getPermissions() == null
                ? Set.of()
                : role.getPermissions().stream()
                        .map(PermissionResponse::from)
                        .collect(Collectors.toSet());

        return RoleResponse.builder()
                .id(role.getId())
                .name(role.getName())
                .systemCode(role.getSystemCode())
                .description(role.getDescription())
                .defaultRole(role.isDefaultRole())
                .createdAt(role.getCreatedAt())
                .updatedAt(role.getLastModifiedAt())
                .permissions(permissions)
                .build();
    }
}
