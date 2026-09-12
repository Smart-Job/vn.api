package org.backend.auth.service.impl;

import org.backend.auth.dto.GoogleUserInfo;
import org.backend.auth.dto.request.ChangePasswordRequest;
import org.backend.auth.dto.request.GoogleLoginRequest;
import org.backend.auth.dto.request.LoginRequest;
import org.backend.auth.dto.request.RefreshTokenRequest;
import org.backend.auth.dto.request.RegisterRequest;
import org.backend.auth.dto.response.AuthResponse;
import org.backend.auth.dto.response.CurrentUserResponse;
import org.backend.auth.entity.AuthProvider;
import org.backend.auth.entity.RefreshToken;
import org.backend.auth.entity.UserAuthProvider;
import org.backend.auth.repository.RefreshTokenRepository;
import org.backend.auth.repository.UserAuthProviderRepository;
import org.backend.auth.service.AuthService;
import org.backend.auth.service.EmailVerificationService;
import org.backend.auth.service.GoogleIdentityService;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.UnauthorizedException;
import org.backend.common.security.CurrentUserPrincipal;
import org.backend.common.security.JwtService;
import org.backend.company.dto.response.CompanyResponse;
import org.backend.company.entity.Company;
import org.backend.company.repository.CompanyRepository;
import org.backend.user.entity.User;
import org.backend.user.entity.UserSetting;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.backend.user.repository.UserSettingRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

@Service
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final EmailVerificationService emailVerificationService;
    private final GoogleIdentityService googleIdentityService;
    private final UserAuthProviderRepository userAuthProviderRepository;
    private final UserSettingRepository userSettingRepository;
    private final CompanyRepository companyRepository;

    public AuthServiceImpl(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            EmailVerificationService emailVerificationService,
            GoogleIdentityService googleIdentityService,
            UserAuthProviderRepository userAuthProviderRepository,
            UserSettingRepository userSettingRepository,
            CompanyRepository companyRepository) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.emailVerificationService = emailVerificationService;
        this.googleIdentityService = googleIdentityService;
        this.userAuthProviderRepository = userAuthProviderRepository;
        this.userSettingRepository = userSettingRepository;
        this.companyRepository = companyRepository;
    }

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        validatePasswordConfirmation(request.getPassword(), request.getConfirmPassword());

        String email = normalizeEmail(request.getEmail());
        validateEmailAvailable(email, UserRole.JOB_SEEKER);

        User user = createPasswordUser(email, request.getPassword(), request.getFullName(), UserRole.JOB_SEEKER);
        createDefaultUserSetting(user);
        linkAuthProvider(user, AuthProvider.PASSWORD, email, email);
        emailVerificationService.sendVerificationEmail(user);

        return AuthResponse.builder()
                .user(CurrentUserResponse.from(user))
                .build();
    }

    @Override
    @Transactional
    public AuthResponse registerEmployer(RegisterRequest request) {
        validatePasswordConfirmation(request.getPassword(), request.getConfirmPassword());

        String email = normalizeEmail(request.getEmail());
        validateEmailAvailable(email, UserRole.EMPLOYER);

        User user = createPasswordUser(email, request.getPassword(), request.getFullName(), UserRole.EMPLOYER);
        Company company = createCompanyForEmployer(user);
        createDefaultUserSetting(user);
        linkAuthProvider(user, AuthProvider.PASSWORD, email, email);
        emailVerificationService.sendVerificationEmail(user);

        return AuthResponse.builder()
                .user(CurrentUserResponse.from(user))
                .company(CompanyResponse.from(company))
                .build();
    }

    @Override
    @Transactional
    public AuthResponse login(LoginRequest request) {
        return loginWithPassword(request, UserRole.JOB_SEEKER);
    }

    @Override
    @Transactional
    public AuthResponse loginEmployer(LoginRequest request) {
        return loginWithPassword(request, UserRole.EMPLOYER);
    }

    @Override
    @Transactional
    public AuthResponse loginWithGoogle(GoogleLoginRequest request) {
        GoogleUserInfo googleUser = googleIdentityService.verifyIdToken(request.getIdToken());

        User user = userAuthProviderRepository
                .findByProviderAndProviderUserId(AuthProvider.GOOGLE, googleUser.getSubject())
                .map(UserAuthProvider::getUser)
                .orElseGet(() -> findOrCreateUserAndLinkGoogle(googleUser));

        if (!user.isActive()) {
            throw new UnauthorizedException(ErrorMessage.AUTH_ACCOUNT_INACTIVE);
        }

        if (!user.isEmailVerified()) {
            user.setEmailVerified(true);
        }
        user.setLastLoginAt(Instant.now());
        userRepository.save(user);

        return issueAuthResponse(user);
    }

    @Override
    @Transactional
    public AuthResponse refreshToken(RefreshTokenRequest request) {
        Long userId = jwtService.getRefreshTokenUserId(request.getRefreshToken());
        RefreshToken refreshToken = refreshTokenRepository.findByTokenHash(hashToken(request.getRefreshToken()))
                .orElseThrow(() -> new UnauthorizedException(ErrorMessage.AUTH_REFRESH_TOKEN_EXPIRED));

        if (!refreshToken.isActive()
                || !refreshToken.getUser().isActive()
                || !refreshToken.getUser().isEmailVerified()
                || !refreshToken.getUser().getId().equals(userId)) {
            throw new UnauthorizedException(ErrorMessage.AUTH_REFRESH_TOKEN_EXPIRED);
        }

        refreshToken.revoke();
        refreshTokenRepository.save(refreshToken);

        return issueAuthResponse(refreshToken.getUser());
    }

    @Override
    @Transactional
    public void verifyEmail(String token) {
        emailVerificationService.verifyEmail(token);
    }

    @Override
    @Transactional
    public void logout() {
        refreshTokenRepository.deleteByUser(getRequiredCurrentUser());
    }

    @Override
    @Transactional(readOnly = true)
    public CurrentUserResponse getCurrentUser() {
        return CurrentUserResponse.from(getRequiredCurrentUserWithRolesAndPermissions());
    }

    @Override
    @Transactional(readOnly = true)
    public AuthResponse getCurrentEmployer() {
        User user = getRequiredCurrentUserWithRolesAndPermissions();
        if (user.getRole() != UserRole.EMPLOYER) {
            throw new UnauthorizedException(ErrorMessage.AUTH_INVALID_EMPLOYER_ACCOUNT);
        }

        return AuthResponse.builder()
                .user(CurrentUserResponse.from(user))
                .company(CompanyResponse.from(getCompany(user)))
                .build();
    }

    @Override
    @Transactional
    public void changePassword(ChangePasswordRequest request) {
        validatePasswordConfirmation(request.getNewPassword(), request.getConfirmPassword());

        User user = getRequiredCurrentUser();
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new BadRequestException(ErrorMessage.AUTH_CURRENT_PASSWORD_INVALID);
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        refreshTokenRepository.deleteByUser(user);
    }

    private AuthResponse loginWithPassword(LoginRequest request, UserRole requiredRole) {
        String email = normalizeEmail(request.getEmail());

        User user = userRepository
                .findByEmailIgnoreCaseAndRole(email, requiredRole)
                .orElseThrow(() ->
                        new UnauthorizedException(
                                ErrorMessage.AUTH_INVALID_USERNAME_OR_PASSWORD
                        )
                );

        if (!user.isActive()) {
            throw new UnauthorizedException(
                    ErrorMessage.AUTH_ACCOUNT_INACTIVE
            );
        }

        if (!user.isEmailVerified()) {
            throw new UnauthorizedException(
                    ErrorMessage.AUTH_EMAIL_NOT_VERIFIED
            );
        }

        if (user.getPassword() == null) {
            throw new UnauthorizedException(
                    ErrorMessage.AUTH_PASSWORD_LOGIN_NOT_AVAILABLE
            );
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new UnauthorizedException(
                    ErrorMessage.AUTH_INVALID_USERNAME_OR_PASSWORD
            );
        }

        user.setLastLoginAt(Instant.now());
        userRepository.save(user);

        return issueAuthResponse(user);
    }

    private AuthResponse issueAuthResponse(User user) {
        String accessToken = jwtService.generateAccessToken(user);
        String refreshToken = jwtService.generateRefreshToken(user);

        refreshTokenRepository.save(RefreshToken.builder()
                .tokenHash(hashToken(refreshToken))
                .user(user)
                .expiresAt(jwtService.getRefreshTokenExpiresAt())
                .build());

        User userWithRolesAndPermissions = getUserWithRolesAndPermissions(user.getId());

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .user(CurrentUserResponse.from(userWithRolesAndPermissions))
                .company(CompanyResponse.from(getCompany(userWithRolesAndPermissions)))
                .build();
    }

    private Company createCompanyForEmployer(User user) {
        if (companyRepository.existsByOwnerId(user.getId())) {
            return getCompany(user);
        }

        return companyRepository.save(Company.builder()
                .owner(user)
                .build());
    }

    private Company getCompany(User user) {
        if (user.getRole() != UserRole.EMPLOYER) {
            return null;
        }
        return companyRepository.findByOwnerId(user.getId()).orElse(null);
    }

    private User findOrCreateUserAndLinkGoogle(GoogleUserInfo googleUser) {
        User user = userRepository.findByEmailIgnoreCaseAndRole(googleUser.getEmail(), UserRole.JOB_SEEKER)
                .orElseGet(() -> createGoogleUser(googleUser));

        linkAuthProvider(user, AuthProvider.GOOGLE, googleUser.getSubject(), googleUser.getEmail());
        return user;
    }

    private User createPasswordUser(String email, String password, String fullName, UserRole role) {
        return userRepository.save(User.builder()
                .email(email)
                .password(passwordEncoder.encode(password))
                .fullName(fullName.trim())
                .role(role)
                .active(true)
                .emailVerified(false)
                .build());
    }

    private User createGoogleUser(GoogleUserInfo googleUser) {
        User user = userRepository.save(User.builder()
                .email(googleUser.getEmail())
                .password(null)
                .fullName(googleUser.getFullName().trim())
                .role(UserRole.JOB_SEEKER)
                .active(true)
                .emailVerified(true)
                .build());
        createDefaultUserSetting(user);
        return user;
    }

    private void createDefaultUserSetting(User user) {
        if (userSettingRepository.existsByUserId(user.getId())) {
            return;
        }

        userSettingRepository.save(UserSetting.builder()
                .user(user)
                .build());
    }

    private void linkAuthProvider(User user, AuthProvider provider, String providerUserId, String email) {
        if (userAuthProviderRepository.existsByUserIdAndProvider(user.getId(), provider)) {
            return;
        }

        String scopedProviderUserId = provider == AuthProvider.PASSWORD
                ? user.getRole().name() + ":" + providerUserId
                : providerUserId;

        userAuthProviderRepository.save(UserAuthProvider.builder()
                .user(user)
                .provider(provider)
                .providerUserId(scopedProviderUserId)
                .email(email)
                .build());
    }

    private User getRequiredCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof CurrentUserPrincipal principal)) {
            throw new UnauthorizedException(ErrorMessage.COMMON_UNAUTHORIZED);
        }

        return userRepository.findById(principal.id())
                .orElseThrow(() -> new UnauthorizedException(ErrorMessage.COMMON_UNAUTHORIZED));
    }

    private User getRequiredCurrentUserWithRolesAndPermissions() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof CurrentUserPrincipal principal)) {
            throw new UnauthorizedException(ErrorMessage.COMMON_UNAUTHORIZED);
        }

        return getUserWithRolesAndPermissions(principal.id());
    }

    private User getUserWithRolesAndPermissions(Long userId) {
        return userRepository.findByIdWithRolesAndPermissions(userId)
                .orElseThrow(() -> new UnauthorizedException(ErrorMessage.COMMON_UNAUTHORIZED));
    }

    private void validateEmailAvailable(String email, UserRole role) {
        if (userRepository.existsByEmailIgnoreCaseAndRole(email, role)) {
            throw new ConflictException(ErrorMessage.AUTH_EMAIL_ALREADY_EXISTS);
        }
    }

    private void validatePasswordConfirmation(String password, String confirmPassword) {
        if (!password.equals(confirmPassword)) {
            throw new BadRequestException(ErrorMessage.AUTH_PASSWORD_NOT_MATCH);
        }
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception exception) {
            throw new IllegalStateException("Cannot hash refresh token", exception);
        }
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }
}
