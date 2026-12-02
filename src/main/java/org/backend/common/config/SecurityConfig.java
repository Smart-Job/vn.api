package org.backend.common.config;

import jakarta.servlet.DispatcherType;
import lombok.RequiredArgsConstructor;
import org.backend.common.security.AdminRequestAuthorizationManager;
import org.backend.common.security.CustomAccessDeniedHandler;
import org.backend.common.security.CustomAuthenticationEntryPoint;
import org.backend.common.security.JwtAuthenticationFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final CustomAuthenticationEntryPoint customAuthenticationEntryPoint;
    private final CustomAccessDeniedHandler customAccessDeniedHandler;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(customAuthenticationEntryPoint)
                        .accessDeniedHandler(customAccessDeniedHandler))
                .authorizeHttpRequests(auth -> auth
                        // SSE (/api/v1/notifications/stream) đóng bằng async dispatch: request gốc đã được xác thực
                        .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/auth/register",
                                "/api/v1/auth/employer/register",
                                "/api/v1/auth/login",
                                "/api/v1/auth/employer/login",
                                "/api/v1/auth/admin/login",
                                "/api/v1/auth/google",
                                "/api/v1/auth/refresh-token",
                                "/api/v1/posts/search",
                                "/api/v1/agent/chat",
                                "/api/v1/posts/featured/search",
                                "/api/v1/webhooks/videosdk/*").permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/auth/verify-email",
                                "/api/v1/lookups/**",
                                "/api/v1/posts/*",
                                "/api/v1/posts/*/similar",
                                "/api/v1/companies/featured",
                                "/api/v1/companies/search",
                                "/api/v1/companies/*",
                                "/api/v1/companies/*/posts",
                                "/api/v1/home",
                                "/api/v1/home/**",
                                "/api/v1/addresses/provinces",
                                "/api/v1/addresses/provinces/*/wards",
                                "/api/v1/files/*/download",
                                "/api/v1/webhooks/vnpay/ipn",
                                "/api/v1/payments/vnpay/return",
                                "/showcase/**",
                                "/resume-template-previews/**",
                                "/resume-test/**").permitAll()
                        .requestMatchers(
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs/**",
                                "/webjars/**",
                                "/actuator/health",
                                "/actuator/health/**",
                                "/actuator/info").permitAll()
                        .requestMatchers("/api/v1/admin", "/api/v1/admin/**")
                        .access(new AdminRequestAuthorizationManager())
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new org.backend.audit.AdminAuditRequestFilter(), JwtAuthenticationFilter.class);

        return http.build();
    }
}
