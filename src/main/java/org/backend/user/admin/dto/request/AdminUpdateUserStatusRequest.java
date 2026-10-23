package org.backend.user.admin.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AdminUpdateUserStatusRequest {

    @NotNull(message = "Trạng thái tài khoản không được để trống")
    private Boolean active;
    @NotNull @jakarta.validation.constraints.PositiveOrZero
    private Long expectedVersion;
    @NotNull
    private AccountActionReason reasonCode;
}
