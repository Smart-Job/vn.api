package org.backend.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class GoogleLoginRequest {

    @NotBlank(message = "AUTH_VALID_GOOGLE_ID_TOKEN_REQUIRED")
    private String idToken;
}


