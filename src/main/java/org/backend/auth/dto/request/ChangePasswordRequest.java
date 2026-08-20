package org.backend.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChangePasswordRequest {

    @NotBlank(message = "AUTH_VALID_CURRENT_PASSWORD_REQUIRED")
    private String currentPassword;

    @NotBlank(message = "AUTH_VALID_NEW_PASSWORD_REQUIRED")
    @Size(min = 8, max = 50, message = "AUTH_VALID_NEW_PASSWORD_SIZE")
    private String newPassword;

    @NotBlank(message = "AUTH_VALID_CONFIRM_PASSWORD_REQUIRED")
    private String confirmPassword;
}


