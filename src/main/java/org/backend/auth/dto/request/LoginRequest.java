package org.backend.auth.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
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
public class LoginRequest {

    @NotBlank(message = "AUTH_VALID_EMAIL_REQUIRED")
    @Email(message = "AUTH_VALID_EMAIL_FORMAT")
    private String email;

    @NotBlank(message = "AUTH_VALID_PASSWORD_REQUIRED")
    private String password;
}
