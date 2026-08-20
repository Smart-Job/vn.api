package org.backend.user.admin.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AdminUpdateEmailVerificationRequest {

    @NotNull(message = "Trạng thái xác thực email không được để trống")
    private Boolean emailVerified;
}
