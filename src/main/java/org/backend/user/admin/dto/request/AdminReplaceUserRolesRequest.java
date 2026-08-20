package org.backend.user.admin.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.Set;

@Getter
@Setter
public class AdminReplaceUserRolesRequest {

    @NotNull(message = "Danh sách vai trò không được để trống")
    private Set<Long> roleIds;
}
