package org.backend.auth.service;

import org.backend.user.entity.User;

public interface EmailVerificationService {

    void sendVerificationEmail(User user);

    void verifyEmail(String token);
}
