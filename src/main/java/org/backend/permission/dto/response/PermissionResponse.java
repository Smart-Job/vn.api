package org.backend.permission.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.permission.entity.Permission;

import java.time.Instant;

@Getter
@Builder
public class PermissionResponse {

    private Long id;
    private String name;
    private String description;
    private Instant createdAt;
    private Instant updatedAt;

    public static PermissionResponse from(Permission permission) {
        return PermissionResponse.builder()
                .id(permission.getId())
                .name(permission.getName())
                .description(permission.getDescription())
                .createdAt(permission.getCreatedAt())
                .updatedAt(permission.getLastModifiedAt())
                .build();
    }
}
