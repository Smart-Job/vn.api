package org.backend.user.admin.dto.request;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
public class AdminUpdateEmailVerificationRequest {
    @NotNull private Boolean emailVerified;
    @NotNull @PositiveOrZero private Long expectedVersion;
    @NotNull private AccountActionReason reasonCode;
    @NotBlank @Size(max = 100) @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9._:/-]*") private String supportReference;
}
