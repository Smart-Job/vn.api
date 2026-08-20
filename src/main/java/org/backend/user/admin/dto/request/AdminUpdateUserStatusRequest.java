package org.backend.user.admin.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.backend.user.admin.enums.UserAccountStatus;

@Getter
@Setter
public class AdminUpdateUserStatusRequest {

    @NotNull(message = "Trạng thái tài khoản không được để trống")
    private UserAccountStatus status;
}
