package org.backend.auth.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.auth.entity.EmailVerificationToken;
import org.backend.auth.repository.EmailVerificationTokenRepository;
import org.backend.auth.service.EmailVerificationService;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.notification.email.config.EmailProperties;
import org.backend.notification.email.enums.EmailTemplateCode;
import org.backend.notification.email.service.EmailService;
import org.backend.user.entity.User;
import org.backend.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class EmailVerificationServiceImpl implements EmailVerificationService {

    private static final int VERIFICATION_TOKEN_BYTE_LENGTH = 64;

    private final EmailVerificationTokenRepository emailVerificationTokenRepository;
    private final UserRepository userRepository;
    private final EmailProperties emailProperties;
    private final EmailService emailService;
    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    @Transactional
    public void sendVerificationEmail(User user) {
        emailVerificationTokenRepository.deleteByUser(user);

        String rawToken = generateToken();
        Instant expiresAt = Instant.now().plusMillis(emailProperties.getVerificationExpirationMs());

        emailVerificationTokenRepository.save(EmailVerificationToken.builder()
                .tokenHash(hashToken(rawToken))
                .user(user)
                .expiresAt(expiresAt)
                .build());

        String verificationUrl = UriComponentsBuilder
                .fromUriString(emailProperties.getVerificationUrl())
                .queryParam("token", rawToken)
                .toUriString();

        emailService.sendTemplateEmail(
                user.getEmail(),
                EmailTemplateCode.EMAIL_VERIFICATION,
                Map.of(
                        "fullName", user.getFullName(),
                        "verificationUrl", verificationUrl,
                        "expiresInMinutes", String.valueOf(getExpirationMinutes())));
    }

    @Override
    @Transactional
    public void verifyEmail(String token) {
        EmailVerificationToken verificationToken = emailVerificationTokenRepository.findByTokenHash(hashToken(token))
                .orElseThrow(() -> new BadRequestException(ErrorMessage.AUTH_EMAIL_VERIFICATION_TOKEN_INVALID));

        if (verificationToken.isVerified()) {
            throw new BadRequestException(ErrorMessage.AUTH_EMAIL_ALREADY_VERIFIED);
        }

        if (verificationToken.isExpired()) {
            throw new BadRequestException(ErrorMessage.AUTH_EMAIL_VERIFICATION_LINK_EXPIRED);
        }

        User user = verificationToken.getUser();
        user.setEmailVerified(true);
        verificationToken.setVerifiedAt(Instant.now());

        userRepository.save(user);
        emailVerificationTokenRepository.save(verificationToken);
    }

    private long getExpirationMinutes() {
        return Duration.ofMillis(emailProperties.getVerificationExpirationMs()).toMinutes();
    }

    private String generateToken() {
        byte[] bytes = new byte[VERIFICATION_TOKEN_BYTE_LENGTH];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception exception) {
            throw new IllegalStateException("Cannot hash email verification token", exception);
        }
    }
}




