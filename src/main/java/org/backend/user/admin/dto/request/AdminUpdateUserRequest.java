package org.backend.user.admin.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.backend.user.enums.UserRole;

@Getter
@Setter
public class AdminUpdateUserRequest {

    @Size(max = 100, message = "Họ và tên không được vượt quá 100 ký tự")
    private String fullName;

    @jakarta.validation.constraints.NotNull
    @jakarta.validation.constraints.PositiveOrZero
    private Long expectedVersion;

    private UserRole role;

    private Boolean active;

    private Boolean emailVerified;
}
