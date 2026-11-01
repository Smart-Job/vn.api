package org.backend.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.Filter;
import org.backend.common.config.SecurityConfig;
import org.backend.common.config.WebConfig;
import org.backend.common.exception.GlobalExceptionHandler;
import org.backend.common.i18n.ErrorMessageLanguage;
import org.backend.common.response.PageResponse;
import org.backend.company.controller.AdminCompanyController;
import org.backend.company.controller.AdminCompanyVerificationController;
import org.backend.company.service.CompanyService;
import org.backend.permission.entity.Permission;
import org.backend.post.controller.AdminPostController;
import org.backend.post.service.AdminPostReadService;
import org.backend.resume.controller.AdminResumeTemplateController;
import org.backend.resume.service.ResumeCatalogService;
import org.backend.role.entity.Role;
import org.backend.user.admin.controller.AdminUserManagementController;
import org.backend.user.admin.service.AdminUserManagementService;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.backend.user.repository.UserSettingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real production filter chain, JWT filter, method security and all Admin controllers.
 * Repositories and business services are mocked: this suite tests the HTTP security boundary.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = AdminApiBoundaryTest.TestConfig.class)
@WebAppConfiguration
class AdminApiBoundaryTest {
    private static Object previousMessageResolver;
    @Autowired private WebApplicationContext context;
    @Autowired private UserRepository users;
    @Autowired private JwtService jwt;
    @Autowired private AdminUserManagementService userManagement;
    @Autowired private AdminPostReadService posts;
    @Autowired private RequestMappingHandlerMapping mappings;
    @Autowired private ObjectMapper mapper;
    private MockMvc mvc;

    @BeforeAll
    static void rememberGlobalMessageResolver() {
        previousMessageResolver = ReflectionTestUtils.getField(ErrorMessageLanguage.class, "instance");
    }

    @AfterAll
    static void restoreGlobalMessageResolver() {
        // The real i18n configuration registers a process-wide resolver at @PostConstruct.
        // Do not let this MVC context change standalone tests that use their own mocked i18n.
        ReflectionTestUtils.setField(ErrorMessageLanguage.class, "instance", previousMessageResolver);
    }

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        reset(users, userManagement, posts);
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
    }

    @Test
    void nonAdminWithMatchingPermissionCannotReadUsers() throws Exception {
        User employer = actor(UserRole.EMPLOYER, "internal_user_read");
        mvc.perform(get("/api/v1/admin/users").header("Authorization", bearer(employer)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("success").value(false));
        verifyNoInteractions(userManagement);
    }

    @TestFactory
    Stream<DynamicTest> everyAdminActionRequiresBothActorAndItsPermission() {
        return AdminApiContract.endpoints(mappings).stream().flatMap(endpoint -> Stream.of(
                DynamicTest.dynamicTest(endpoint.id() + " anonymous", () -> check(endpoint, null, 401)),
                DynamicTest.dynamicTest(endpoint.id() + " job seeker with colliding ADMIN role", () ->
                        check(endpoint, actor(UserRole.JOB_SEEKER, endpoint.permission()), 403)),
                DynamicTest.dynamicTest(endpoint.id() + " employer with colliding ADMIN role", () ->
                        check(endpoint, actor(UserRole.EMPLOYER, endpoint.permission()), 403)),
                DynamicTest.dynamicTest(endpoint.id() + " admin without permission", () ->
                        check(endpoint, actor(UserRole.ADMIN, null), 403)),
                DynamicTest.dynamicTest(endpoint.id() + " admin with unrelated permission", () ->
                        check(endpoint, actor(UserRole.ADMIN, "unrelated_permission"), 403)),
                DynamicTest.dynamicTest(endpoint.id() + " admin with matching permission", () ->
                        check(endpoint, actor(UserRole.ADMIN, endpoint.permission()), 200))));
    }

    @Test
    void registeredAdminApisMatchPublishedContract() throws Exception {
        AdminApiContract.verify(mapper, mappings);
    }

    @TestFactory
    Stream<DynamicTest> retiredActionsStayUnavailableEvenWithLegacyPermissions() {
        return List.of(
                "POST /api/v1/admin/applications/search", "GET /api/v1/admin/applications/1",
                "GET /api/v1/admin/applications/1/resume", "GET /api/v1/admin/applications/1/histories",
                "GET /api/v1/admin/applications/1/notes", "GET /api/v1/admin/users/1/resumes",
                "GET /api/v1/admin/users/1/resumes/2", "GET /api/v1/admin/roles",
                "GET /api/v1/admin/roles/1", "POST /api/v1/admin/roles", "PUT /api/v1/admin/roles/1",
                "DELETE /api/v1/admin/roles/1", "POST /api/v1/admin/roles/1/permissions",
                "DELETE /api/v1/admin/roles/1/permissions", "GET /api/v1/admin/permissions",
                "GET /api/v1/admin/permissions/1", "POST /api/v1/admin/users/1/roles",
                "DELETE /api/v1/admin/users/1/roles/2", "PATCH /api/v1/admin/users/1",
                "PATCH /api/v1/admin/users/1/email-verification", "PATCH /api/v1/admin/companies/1")
                .stream().map(action -> DynamicTest.dynamicTest(action, () -> {
                    User admin = actor(UserRole.ADMIN, null);
                    admin.getRoles().iterator().next().setPermissions(Stream.of(
                            "application_admin_read", "resume_admin_read", "role_read", "role_create",
                            "role_update", "role_delete", "role_assign_permission", "role_unassign_permission",
                            "permission_read", "internal_user_assign_role", "internal_user_remove_role",
                            "internal_user_update", "internal_user_email_verification_update", "company_profile_update")
                            .map(name -> Permission.builder().name(name).build()).collect(java.util.stream.Collectors.toSet()));
                    String[] parts = action.split(" ", 2);
                    mvc.perform(request(HttpMethod.valueOf(parts[0]), parts[1])
                                    .header("Authorization", bearer(admin))
                                    .contentType("application/json").content("{}"))
                            .andExpect(result -> assertTrue(Set.of(404, 405).contains(result.getResponse().getStatus()),
                                    action + " must have no live handler: " + result.getResponse().getStatus()));
                }));
    }

    @Test
    void inactiveAndUnverifiedAdminsAreRejectedByJwtFilter() throws Exception {
        User admin = actor(UserRole.ADMIN, "internal_user_read");
        admin.setActive(false);
        mvc.perform(get("/api/v1/admin/users").header("Authorization", bearer(admin)))
                .andExpect(status().isUnauthorized());
        admin.setActive(true);
        admin.setEmailVerified(false);
        mvc.perform(get("/api/v1/admin/users").header("Authorization", bearer(admin)))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(userManagement);
    }

    @Test
    void permissionAndActorAreReloadedForTheSameAccessToken() throws Exception {
        User admin = actor(UserRole.ADMIN, "internal_user_read");
        String token = bearer(admin);
        mvc.perform(get("/api/v1/admin/users").header("Authorization", token)).andExpect(status().isOk());
        admin.setRoles(Set.of());
        mvc.perform(get("/api/v1/admin/users").header("Authorization", token)).andExpect(status().isForbidden());
        admin.setRoles(actor(UserRole.ADMIN, "internal_user_read").getRoles());
        admin.setRole(UserRole.EMPLOYER);
        mvc.perform(get("/api/v1/admin/users").header("Authorization", token)).andExpect(status().isForbidden());
        verify(userManagement, times(1)).getUsers(any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void refreshTokenCannotEnterAdminApi() throws Exception {
        User admin = actor(UserRole.ADMIN, "internal_user_read");
        mvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + jwt.generateRefreshToken(admin)))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(userManagement);
    }

    @Test
    void nonAdminIsRejectedBeforeAdminPayloadBinding() throws Exception {
        mvc.perform(patch("/api/v1/admin/users/1/status").contentType("application/json").content("invalid-json")
                        .header("Authorization", bearer(actor(UserRole.EMPLOYER, "internal_user_status_update"))))
                .andExpect(status().isForbidden()).andExpect(jsonPath("success").value(false));
        verifyNoInteractions(userManagement);
    }

    @Test
    void nonAdminCannotUseHeadOrAnApplicationContextPath() throws Exception {
        String token = bearer(actor(UserRole.EMPLOYER, "internal_user_read"));
        mvc.perform(head("/api/v1/admin/users").header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(get("/smartjob/api/v1/admin/users").contextPath("/smartjob")
                        .header("Authorization", token)).andExpect(status().isForbidden());
        verifyNoInteractions(userManagement);
    }

    @Test
    void adminBoundaryAlsoCoversFutureRoutesAndTheRootPath() throws Exception {
        for (String path : List.of("/api/v1/admin", "/api/v1/admin/future-boundary-probe")) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("Authorization", bearer(actor(UserRole.EMPLOYER, null))))
                    .andExpect(status().isForbidden());
            mvc.perform(get(path).header("Authorization", bearer(actor(UserRole.ADMIN, null))))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void ordinaryAuthenticatedRoutesAndCorsPreflightKeepWorking() throws Exception {
        mvc.perform(get("/api/v1/boundary-probe")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/boundary-probe").header("Authorization", bearer(actor(UserRole.EMPLOYER, null))))
                .andExpect(status().isOk());
        mvc.perform(options("/api/v1/admin/users")
                        .header("Origin", "http://localhost:4200")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"));
    }

    @Test
    void existingItemsAndContentPaginationEnvelopesArePreserved() throws Exception {
        when(userManagement.getUsers(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(PageResponse.from(Page.empty(PageRequest.of(0, 20))));
        when(posts.searchAdminPosts(any())).thenReturn(Page.empty(PageRequest.of(0, 20)));
        mvc.perform(get("/api/v1/admin/users").header("Authorization", bearer(actor(UserRole.ADMIN, "internal_user_read"))))
                .andExpect(status().isOk()).andExpect(jsonPath("data.items").isArray())
                .andExpect(jsonPath("data.totalItems").value(0)).andExpect(jsonPath("data.content").doesNotExist());
        mvc.perform(post("/api/v1/admin/posts/search").header("Authorization", bearer(actor(UserRole.ADMIN, "post_admin_read"))))
                .andExpect(status().isOk()).andExpect(jsonPath("data.content").isArray())
                .andExpect(jsonPath("data.totalElements").value(0)).andExpect(jsonPath("data.items").doesNotExist());
    }

    private void check(AdminApiContract.Endpoint endpoint, User user, int expected) throws Exception {
        reset(users, userManagement, posts);
        MockHttpServletRequestBuilder request = request(HttpMethod.valueOf(endpoint.method()),
                endpoint.path().replaceAll("\\{[^}]+}", "1"));
        String body = exampleBody(endpoint);
        if (body != null) request.contentType("application/json").content(body);
        if (user != null) request.header("Authorization", bearer(user));
        mvc.perform(request).andExpect(status().is(expected))
                .andExpect(jsonPath("success").value(expected == 200));
    }

    private String exampleBody(AdminApiContract.Endpoint endpoint) {
        if (endpoint.bodyType() == null) return null;
        if (endpoint.bodyType().contains("java.util.Set")) return "[1]";
        String simpleType = endpoint.bodyType().substring(endpoint.bodyType().lastIndexOf('.') + 1);
        return switch (simpleType) {
            case "CreateLookupRequest" -> "{\"type\":\"POST_SKILL\",\"code\":\"JAVA\",\"name\":\"Java\",\"displayOrder\":1}";
            case "UpdateLookupRequest" -> "{\"name\":\"Java\",\"displayOrder\":1,\"expectedVersion\":0}";
            case "LookupStatusRequest" -> "{\"active\":false,\"expectedVersion\":0,\"reason\":\"Retired\"}";
            case "PostReviewRequest" -> "{\"expectedVersion\":0,\"expectedContentRevision\":0}";
            case "PostRejectRequest" -> "{\"expectedVersion\":0,\"expectedContentRevision\":0,\"reason\":\"Invalid content\"}";
            case "PostModerateRequest" -> "{\"expectedVersion\":0,\"reason\":\"Policy violation\"}";
            case "UpdateResumeTemplateActiveRequest" -> "{\"active\":false}";
            case "AdminUpdateResumeTemplateActiveRequest" -> "{\"active\":false,\"expectedVersion\":0}";
            case "AdminUpdateResumeTemplateRequest" -> "{\"name\":\"Basic\",\"templateHtml\":\"<div>CV</div>\",\"expectedVersion\":0}";
            case "AdminUpdateUserStatusRequest" -> "{\"active\":false,\"expectedVersion\":0,\"reasonCode\":\"POLICY_VIOLATION\"}";
            case "AdminUpdateCompanyVerificationStatusRequest" -> "{\"expectedVersion\":0,\"verificationStatus\":\"REJECTED\",\"note\":\"Reviewed\"}";
            case "ApproveCompanyVerificationRequest" -> "{\"expectedVersion\":0,\"note\":\"Reviewed\"}";
            case "RejectCompanyVerificationRequest" -> "{\"expectedVersion\":0,\"rejectionReason\":\"Missing document\"}";
            case "SubscriptionPlanRequest" -> "{\"code\":\"VIP\",\"name\":\"VIP\",\"monthlyPrice\":299000,\"featuredDays\":7,"
                    + "\"postVisibleDays\":30,\"listingPriority\":1}";
            case "BillingPeriodRequest" -> "{\"months\":6,\"discountPercent\":10}";
            case "SubscriptionGrantRequest" -> "{\"companyId\":1,\"planCode\":\"VIP\",\"months\":1,\"reason\":\"Demo grant for review\"}";
            case "CreateResumeTemplateRequest", "UpdateResumeTemplateRequest" ->
                    "{\"code\":\"basic\",\"name\":\"Basic\",\"templateHtml\":\"<div>CV</div>\"}";
            default -> "{}";
        };
    }

    private User actor(UserRole actor, String permission) {
        // Deliberately collide with the actor authority emitted by JwtAuthenticationFilter.
        Role customRole = Role.builder().id(10L).name("ADMIN").permissions(permission == null ? Set.of() :
                Set.of(Permission.builder().id(20L).name(permission).build())).build();
        return User.builder().id(7L).email("boundary@example.com").fullName("Boundary test")
                .role(actor).active(true).emailVerified(true).roles(Set.of(customRole)).build();
    }

    private String bearer(User user) {
        when(users.findByIdWithRolesAndPermissions(user.getId())).thenReturn(Optional.of(user));
        return "Bearer " + jwt.generateAccessToken(user);
    }

    @Configuration
    @EnableWebMvc
    @Import({SecurityConfig.class, WebConfig.class, ErrorMessageLanguage.class, JwtAuthenticationFilter.class,
            CustomAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class, GlobalExceptionHandler.class,
            AdminUserManagementController.class, AdminCompanyController.class, AdminCompanyVerificationController.class,
            AdminPostController.class, org.backend.post.controller.AdminPostModerationController.class, AdminResumeTemplateController.class,
            org.backend.dashboard.AdminDashboardController.class,
            org.backend.audit.AdminAuditController.class, org.backend.lookup.controller.AdminLookupController.class,
            org.backend.payment.controller.AdminPaymentController.class, org.backend.payment.controller.AdminSubscriptionController.class,
            BoundaryProbe.class})
    static class TestConfig {
        @Bean ObjectMapper objectMapper() { return new ObjectMapper().findAndRegisterModules(); }
        @Bean UserRepository users() { return mock(UserRepository.class); }
        @Bean UserSettingRepository settings() { return mock(UserSettingRepository.class); }
        @Bean AdminUserManagementService userManagement() { return mock(AdminUserManagementService.class); }
        @Bean org.backend.audit.AdminAuditRepository auditRepository() {
            var repository = mock(org.backend.audit.AdminAuditRepository.class);
            when(repository.findAll(any(org.springframework.data.jpa.domain.Specification.class), any(org.springframework.data.domain.Pageable.class)))
                    .thenReturn(Page.empty(PageRequest.of(0, 20)));
            return repository;
        }
        @Bean org.backend.lookup.service.AdminLookupService lookups() { return mock(org.backend.lookup.service.AdminLookupService.class); }
        @Bean org.backend.dashboard.AdminDashboardService dashboard() { return mock(org.backend.dashboard.AdminDashboardService.class); }
        @Bean org.backend.post.service.AdminPostModerationService postModeration() { return mock(org.backend.post.service.AdminPostModerationService.class); }
        @Bean CompanyService companies() { return mock(CompanyService.class); }
        @Bean org.backend.company.service.AdminCompanyReadService adminCompanyRead() { return mock(org.backend.company.service.AdminCompanyReadService.class); }
        @Bean AdminPostReadService posts() { return mock(AdminPostReadService.class); }
        @Bean org.backend.resume.service.AdminResumeTemplateService templates() { return mock(org.backend.resume.service.AdminResumeTemplateService.class); }
        @Bean org.backend.payment.service.AdminPaymentService adminPayments() { return mock(org.backend.payment.service.AdminPaymentService.class); }
        @Bean org.backend.payment.service.AdminSubscriptionService adminSubscriptions() { return mock(org.backend.payment.service.AdminSubscriptionService.class); }
        @Bean JwtService jwt() {
            JwtProperties properties = new JwtProperties();
            properties.setSecret(JwtServiceTest.TEST_SECRET);
            properties.setAccessTokenExpirationMs(60_000);
            properties.setRefreshTokenExpirationMs(120_000);
            return new JwtService(properties);
        }
    }

    @RestController
    static class BoundaryProbe {
        @GetMapping({"/api/v1/admin", "/api/v1/admin/future-boundary-probe", "/api/v1/boundary-probe"})
        public String get() { return "ok"; }
    }
}
