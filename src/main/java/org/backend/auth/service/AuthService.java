package org.backend.auth.service;

import org.backend.auth.dto.request.ChangePasswordRequest;
import org.backend.auth.dto.request.GoogleLoginRequest;
import org.backend.auth.dto.request.LoginRequest;
import org.backend.auth.dto.request.RefreshTokenRequest;
import org.backend.auth.dto.request.RegisterRequest;
import org.backend.auth.dto.response.AuthResponse;
import org.backend.auth.dto.response.CurrentUserResponse;

public interface AuthService {

    AuthResponse register(RegisterRequest request);

    AuthResponse login(LoginRequest request);

    AuthResponse loginWithGoogle(GoogleLoginRequest request);

    AuthResponse refreshToken(RefreshTokenRequest request);

    void verifyEmail(String token);

    void logout();

    CurrentUserResponse getCurrentUser();

    void changePassword(ChangePasswordRequest request);
}
