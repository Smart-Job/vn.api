package org.backend.role.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

@Getter
@Setter
public class UpdateRoleRequest {

    @jakarta.validation.constraints.NotNull
    @jakarta.validation.constraints.PositiveOrZero
    private Long expectedVersion;

    @NotBlank(message = "ROLE_VALID_NAME_REQUIRED")
    @Size(max = 100, message = "ROLE_VALID_NAME_MAX_100")
    private String name;

    @Size(max = 255, message = "ROLE_VALID_DESCRIPTION_MAX_255")
    private String description;

    private boolean defaultRole;

    private Set<Long> permissionIds = new HashSet<>();
}


