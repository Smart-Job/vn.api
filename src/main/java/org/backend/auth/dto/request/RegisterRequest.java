package org.backend.auth.dto.request;

import jakarta.validation.constraints.Email;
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
public class RegisterRequest {

    @NotBlank(message = "AUTH_VALID_FULL_NAME_REQUIRED")
    @Size(max = 100, message = "AUTH_VALID_FULL_NAME_MAX_100")
    private String fullName;

    @NotBlank(message = "AUTH_VALID_EMAIL_REQUIRED")
    @Email(message = "AUTH_VALID_EMAIL_FORMAT")
    @Size(max = 100, message = "AUTH_VALID_EMAIL_MAX_100")
    private String email;

    @NotBlank(message = "AUTH_VALID_PASSWORD_REQUIRED")
    @Size(min = 8, max = 50, message = "AUTH_VALID_PASSWORD_SIZE")
    private String password;

    @NotBlank(message = "AUTH_VALID_CONFIRM_PASSWORD_REQUIRED")
    private String confirmPassword;
}


