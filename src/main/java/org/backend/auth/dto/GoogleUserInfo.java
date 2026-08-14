package org.backend.auth.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class GoogleUserInfo {

    private String subject;
    private String email;
    private String fullName;
    private boolean emailVerified;
}
