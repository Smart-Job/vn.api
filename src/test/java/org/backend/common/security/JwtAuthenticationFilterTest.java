package org.backend.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.auth.dto.request.LoginRequest;
import org.backend.auth.dto.request.RefreshTokenRequest;
import org.backend.auth.dto.response.AuthResponse;
import org.backend.auth.entity.RefreshToken;
import org.backend.auth.repository.RefreshTokenRepository;
import org.backend.auth.repository.UserAuthProviderRepository;
import org.backend.auth.service.EmailVerificationService;
import org.backend.auth.service.GoogleIdentityService;
import org.backend.auth.service.impl.AuthServiceImpl;
import org.backend.common.exception.UnauthorizedException;
import org.backend.common.i18n.ErrorMessageLanguage;
import org.backend.common.i18n.LanguageContextFilter;
import org.backend.company.repository.CompanyRepository;
import org.backend.user.entity.User;
import org.backend.user.enums.Language;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class JwtAuthenticationFilterTest {

    private final UserRepository users = mock(UserRepository.class);
    private final RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);
    private final UserService userService = mock(UserService.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final Map<String, RefreshToken> storedTokens = new HashMap<>();
    private final User admin = User.builder().id(7L).email("admin@example.com")
            .fullName("Test Admin").password("encoded-password").role(UserRole.ADMIN)
            .active(true).emailVerified(true).build();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private JwtAuthenticationFilter filter;
    private JwtService jwt;
    private AuthServiceImpl auth;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        JwtProperties properties = new JwtProperties();
        properties.setSecret(JwtServiceTest.TEST_SECRET);
        properties.setAccessTokenExpirationMs(60_000);
        properties.setRefreshTokenExpirationMs(120_000);
        jwt = new JwtService(properties);
        filter = new JwtAuthenticationFilter(jwt, users, objectMapper, mock(ErrorMessageLanguage.class));
        auth = new AuthServiceImpl(users, userService, refreshTokens, passwordEncoder, jwt,
                mock(EmailVerificationService.class), mock(GoogleIdentityService.class),
                mock(UserAuthProviderRepository.class), mock(CompanyRepository.class));

        when(users.findByEmailIgnoreCaseAndRole(admin.getEmail(), UserRole.ADMIN)).thenReturn(Optional.of(admin));
        when(users.findByIdWithRolesAndPermissions(admin.getId())).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("test-password", admin.getPassword())).thenReturn(true);
        when(userService.getCurrentUserLogin()).thenReturn(admin);
        when(refreshTokens.save(any(RefreshToken.class))).thenAnswer(invocation -> {
            RefreshToken token = invocation.getArgument(0);
            storedTokens.put(token.getTokenHash(), token);
            return token;
        });
        when(refreshTokens.findByTokenHash(anyString())).thenAnswer(invocation ->
                Optional.ofNullable(storedTokens.get(invocation.getArgument(0))));
        doAnswer(invocation -> {
            storedTokens.values().removeIf(token -> token.getUser().getId().equals(admin.getId()));
            return null;
        }).when(refreshTokens).deleteByUser(admin);
        when(users.incrementTokenVersion(admin.getId())).thenAnswer(invocation -> {
            admin.setTokenVersion(admin.getTokenVersion() + 1);
            return 1;
        });
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void accountLanguageIsAvailableToMvcWhenRequestHasNoHeader() throws Exception {
        admin.setLanguage(Language.EN);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/notifications/unread-count");
        request.setServletPath("/api/v1/notifications/unread-count");
        request.addHeader("Authorization", "Bearer " + jwt.generateAccessToken(admin));

        filter.doFilter(request, new MockHttpServletResponse(), (servletRequest, servletResponse) -> {
            assertEquals(Language.EN.toLocale(), servletRequest.getAttribute(
                    LanguageContextFilter.REQUEST_LOCALE_ATTRIBUTE));
            assertEquals(Language.EN.toLocale(), LocaleContextHolder.getLocale());
        });
    }

    @Test
    void accessTokenAuthenticatesApiRequest() throws Exception {
        MockHttpServletRequest request = apiRequest(jwt.generateAccessToken(admin));
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertSame(request, chain.getRequest());
        assertEquals(200, response.getStatus());
        assertTrue(SecurityContextHolder.getContext().getAuthentication().isAuthenticated());
        assertEquals(admin.getId(), ((CurrentUserPrincipal) SecurityContextHolder.getContext()
                .getAuthentication().getPrincipal()).id());
    }

    @Test
    void refreshTokenIsRejectedBeforeUserLookup() throws Exception {
        assertApiRejects(jwt.generateRefreshToken(admin));

        verifyNoInteractions(users);
    }

    @Test
    void oldTokenVersionIsRejectedEvenIfRefreshTokenRowStillExists() throws Exception {
        AuthResponse loggedIn = auth.loginAdmin(LoginRequest.builder()
                .email(admin.getEmail()).password("test-password").build());
        admin.setTokenVersion(admin.getTokenVersion() + 1);

        assertApiRejects(loggedIn.getAccessToken());
        assertThrows(UnauthorizedException.class,
                () -> auth.refreshToken(refreshRequest(loggedIn.getRefreshToken())));
        assertFalse(storedTokens.isEmpty());
    }

    @Test
    void loginRotationAndLogoutKeepTokenPurposesSeparate() throws Exception {
        AuthResponse loggedIn = auth.loginAdmin(LoginRequest.builder()
                .email(admin.getEmail()).password("test-password").build());
        assertApiRejects(loggedIn.getRefreshToken());

        AuthResponse rotated = auth.refreshToken(refreshRequest(loggedIn.getRefreshToken()));
        assertNotEquals(loggedIn.getRefreshToken(), rotated.getRefreshToken());
        assertEquals(admin.getId(), jwt.getUserId(rotated.getAccessToken()));
        assertThrows(UnauthorizedException.class, () -> auth.refreshToken(refreshRequest(loggedIn.getRefreshToken())));
        assertApiRejects(loggedIn.getRefreshToken());
        assertApiRejects(rotated.getRefreshToken());

        auth.logout();

        assertTrue(storedTokens.isEmpty());
        assertThrows(UnauthorizedException.class, () -> auth.refreshToken(refreshRequest(rotated.getRefreshToken())));
        assertApiRejects(loggedIn.getAccessToken());
        assertApiRejects(rotated.getAccessToken());
        assertApiRejects(rotated.getRefreshToken());
        assertThrows(UnauthorizedException.class, () -> auth.refreshToken(refreshRequest(rotated.getAccessToken())));

        AuthResponse loggedInAgain = auth.loginAdmin(LoginRequest.builder()
                .email(admin.getEmail()).password("test-password").build());
        assertEquals(admin.getId(), jwt.getUserId(loggedInAgain.getAccessToken()));
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(apiRequest(loggedInAgain.getAccessToken()), new MockHttpServletResponse(), chain);
        assertNotNull(chain.getRequest());
    }

    private RefreshTokenRequest refreshRequest(String token) {
        return RefreshTokenRequest.builder().refreshToken(token).build();
    }

    private MockHttpServletRequest apiRequest(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/admin/users");
        request.setServletPath("/api/v1/admin/users");
        request.addHeader("Authorization", "Bearer " + token);
        request.addHeader("Accept-Language", "en");
        return request;
    }

    private void assertApiRejects(String token) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(apiRequest(token), response, chain);

        assertEquals(401, response.getStatus());
        assertFalse(objectMapper.readTree(response.getContentAsString()).get("success").asBoolean());
        assertEquals("AUTH_INVALID_TOKEN", objectMapper.readTree(response.getContentAsString()).get("code").asText());
        assertNull(chain.getRequest(), "Rejected token must not reach the protected endpoint");
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }
}
