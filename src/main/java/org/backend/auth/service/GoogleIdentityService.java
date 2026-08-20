package org.backend.auth.service;

import lombok.RequiredArgsConstructor;
import org.backend.auth.dto.GoogleUserInfo;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class GoogleIdentityService {

    private static final String GOOGLE_JWKS_URI = "https://www.googleapis.com/oauth2/v3/certs";
    private static final List<String> GOOGLE_ISSUERS = List.of("https://accounts.google.com", "accounts.google.com");

    @Value("${app.google.client-id:}")
    private String googleClientId;

    public GoogleUserInfo verifyIdToken(String idToken) {
        if (!StringUtils.hasText(googleClientId)) {
            throw new IllegalStateException("GOOGLE_CLIENT_ID chưa được cấu hình");
        }

        try {
            NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(GOOGLE_JWKS_URI).build();
            decoder.setJwtValidator(googleValidator());
            Jwt jwt = decoder.decode(idToken);

            Boolean emailVerified = jwt.getClaim("email_verified");
            if (!Boolean.TRUE.equals(emailVerified)) {
                throw new BadRequestException(ErrorMessage.AUTH_GOOGLE_EMAIL_NOT_VERIFIED);
            }

            String email = jwt.getClaimAsString("email");
            if (!StringUtils.hasText(email)) {
                throw new BadRequestException(ErrorMessage.AUTH_GOOGLE_TOKEN_EMAIL_MISSING);
            }

            return GoogleUserInfo.builder()
                    .subject(jwt.getSubject())
                    .email(email.trim().toLowerCase())
                    .fullName(defaultIfBlank(jwt.getClaimAsString("name"), email))
                    .emailVerified(true)
                    .build();
        } catch (BadRequestException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BadRequestException(ErrorMessage.AUTH_INVALID_GOOGLE_TOKEN);
        }
    }

    private OAuth2TokenValidator<Jwt> googleValidator() {
        OAuth2TokenValidator<Jwt> timestampValidator = new JwtTimestampValidator();
        OAuth2TokenValidator<Jwt> issuerValidator = token -> token.getIssuer() != null
                && GOOGLE_ISSUERS.contains(token.getIssuer().toString())
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Google issuer không hợp lệ", null));
        OAuth2TokenValidator<Jwt> audienceValidator = new JwtClaimValidator<List<String>>(
                "aud",
                audiences -> audiences != null && audiences.contains(googleClientId)
        );

        return new DelegatingOAuth2TokenValidator<>(timestampValidator, issuerValidator, audienceValidator);
    }

    private String defaultIfBlank(String value, String defaultValue) {
        return StringUtils.hasText(value) ? value : defaultValue;
    }
}



