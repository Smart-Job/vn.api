package org.backend.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.backend.common.constant.AppConstant;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.UnauthorizedException;
import org.backend.common.i18n.ErrorMessageLanguage;
import org.backend.common.i18n.LanguageContextFilter;
import org.backend.common.response.ApiResponse;
import org.backend.user.entity.User;
import org.backend.user.entity.UserSetting;
import org.backend.user.repository.UserRepository;
import org.backend.user.repository.UserSettingRepository;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String ACCEPT_LANGUAGE = "Accept-Language";
    private static final String ACCESS_TOKEN_PARAM = "access_token";
    private static final List<String> QUERY_TOKEN_PATHS = List.of("/api/v1/notifications/stream");

    private static final List<String> PUBLIC_PREFIXES = List.of(
            "/swagger-ui",
            "/v3/api-docs",
            "/webjars",
            "/actuator/health",
            "/actuator/info",
            "/api/v1/lookups"
    );

    private static final List<String> PUBLIC_AUTH_PATHS = List.of(
            "/api/v1/auth/register",
            "/api/v1/auth/employer/register",
            "/api/v1/auth/login",
            "/api/v1/auth/employer/login",
            "/api/v1/auth/admin/login",
            "/api/v1/auth/google",
            "/api/v1/auth/refresh-token",
            "/api/v1/auth/verify-email"
    );

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final UserSettingRepository userSettingRepository;
    private final ObjectMapper objectMapper;
    private final ErrorMessageLanguage errorMessageLanguage;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            UserRepository userRepository,
            UserSettingRepository userSettingRepository,
            ObjectMapper objectMapper,
            ErrorMessageLanguage errorMessageLanguage) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.userSettingRepository = userSettingRepository;
        this.objectMapper = objectMapper;
        this.errorMessageLanguage = errorMessageLanguage;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        String path = request.getServletPath();
        return PUBLIC_AUTH_PATHS.contains(path)
                || PUBLIC_PREFIXES.stream().anyMatch(path::startsWith)
                || "/swagger-ui.html".equals(path);
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {
        String token = getToken(request);
        if (!StringUtils.hasText(token)) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            Long userId = jwtService.getUserId(token);
            User user = userRepository.findByIdWithRolesAndPermissions(userId)
                    .orElseThrow(() -> new UnauthorizedException(ErrorMessage.AUTH_INVALID_TOKEN));

            if (!user.isActive()) {
                throw new UnauthorizedException(ErrorMessage.AUTH_ACCOUNT_INACTIVE);
            }

            if (!user.isEmailVerified()) {
                throw new UnauthorizedException(ErrorMessage.AUTH_EMAIL_NOT_VERIFIED);
            }

            applyUserSettingLocaleIfHeaderMissing(request, user.getId());

            CurrentUserPrincipal principal = CurrentUserPrincipal.from(user);
            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    principal,
                    null,
                    getAuthorities(user));
            SecurityContextHolder.getContext().setAuthentication(authentication);

            filterChain.doFilter(request, response);
        } catch (UnauthorizedException exception) {
            writeUnauthorizedResponse(response, exception);
        }
    }

    private void applyUserSettingLocaleIfHeaderMissing(HttpServletRequest request, Long userId) {
        if (StringUtils.hasText(request.getHeader(ACCEPT_LANGUAGE))) {
            return;
        }

        userSettingRepository.findByUserId(userId)
                .map(UserSetting::getLanguage)
                .ifPresent(language -> {
                    request.setAttribute(LanguageContextFilter.REQUEST_LOCALE_ATTRIBUTE, language.toLocale());
                    LocaleContextHolder.setLocale(language.toLocale());
                });
    }

    private String getToken(HttpServletRequest request) {
        String authorization = request.getHeader(AppConstant.AUTHORIZATION_HEADER);
        if (!StringUtils.hasText(authorization) || !authorization.startsWith(AppConstant.BEARER_AUTH_PREFIX)) {
            // EventSource của trình duyệt không gửi được header, chỉ luồng SSE nhận token qua query
            return QUERY_TOKEN_PATHS.contains(request.getServletPath())
                    ? request.getParameter(ACCESS_TOKEN_PARAM) : null;
        }
        return authorization.substring(AppConstant.BEARER_AUTH_PREFIX.length()).trim();
    }

    private List<SimpleGrantedAuthority> getAuthorities(User user) {
        List<SimpleGrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority(AppConstant.ROLE_PREFIX + user.getRole().name()));

        if (user.getRoles() == null) {
            return authorities;
        }

        user.getRoles().forEach(role -> {
            authorities.add(new SimpleGrantedAuthority(AppConstant.ROLE_PREFIX + role.getName()));
            if (role.getPermissions() != null) {
                role.getPermissions().forEach(permission ->
                        authorities.add(new SimpleGrantedAuthority(permission.getName())));
            }
        });

        return authorities;
    }

    private String resolveExceptionMessage(UnauthorizedException exception) {
        if (exception.getErrorMessage() == null) {
            return exception.getMessage();
        }
        return errorMessageLanguage.get(exception.getErrorMessage().getMessage(), exception.getArgs());
    }

    private void writeUnauthorizedResponse(HttpServletResponse response, UnauthorizedException exception) throws IOException {
        String code = exception.getErrorMessage() == null
                ? ErrorMessage.COMMON_UNAUTHORIZED.name() : exception.getErrorMessage().name();
        ApiResponse<Void> body = ApiResponse.error(code, resolveExceptionMessage(exception), HttpStatus.UNAUTHORIZED.value());
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}

