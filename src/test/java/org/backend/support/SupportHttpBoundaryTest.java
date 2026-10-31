package org.backend.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.servlet.Filter;
import org.backend.common.config.SecurityConfig;
import org.backend.common.i18n.ErrorMessageLanguage;
import org.backend.common.security.*;
import org.backend.support.controller.*;
import org.backend.support.service.SupportService;
import org.backend.user.entity.User;
import org.backend.user.repository.UserRepository;
import org.backend.user.repository.UserSettingRepository;
import org.backend.user.enums.UserRole;
import org.backend.role.entity.Role;
import org.backend.permission.entity.Permission;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.core.env.MapPropertySource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import java.util.*;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real production security/JWT filter plus module MVC guards; business SQL is covered by isolated PostgreSQL tests. */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes=SupportHttpBoundaryTest.Config.class)
@TestPropertySource(properties="support.enabled=true")
@WebAppConfiguration
class SupportHttpBoundaryTest {
    @Configuration
    @EnableWebMvc
    @Import({SecurityConfig.class,ErrorMessageLanguage.class,SupportRequesterController.class,SupportAdminController.class,SupportExceptionAdvice.class,SupportJsonGuard.class})
    static class Config {
        @Bean ObjectMapper objectMapper() { return new ObjectMapper().registerModule(new JavaTimeModule()).disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS); }
        @Bean SupportService supportService() { return mock(SupportService.class); }
        @Bean JwtService jwtService() { return mock(JwtService.class); }
        @Bean UserRepository userRepository() { return mock(UserRepository.class); }
        @Bean UserSettingRepository userSettingRepository() { return mock(UserSettingRepository.class); }
        @Bean JwtAuthenticationFilter jwtFilter(JwtService jwt,UserRepository users,UserSettingRepository settings,ObjectMapper json,ErrorMessageLanguage messages) { return new JwtAuthenticationFilter(jwt,users,settings,json,messages); }
        @Bean CustomAuthenticationEntryPoint entryPoint(ObjectMapper json,ErrorMessageLanguage messages) { return new CustomAuthenticationEntryPoint(json,messages); }
        @Bean CustomAccessDeniedHandler accessDeniedHandler(ObjectMapper json,ErrorMessageLanguage messages) { return new CustomAccessDeniedHandler(json,messages); }
    }
    @Autowired WebApplicationContext context;
    @Autowired JwtService jwt;
    @Autowired UserRepository users;
    @Autowired SupportService service;
    MockMvc mvc;
    private static Object previousMessageResolver;
    @BeforeAll static void rememberResolver() { previousMessageResolver=org.springframework.test.util.ReflectionTestUtils.getField(ErrorMessageLanguage.class,"instance"); }
    @AfterAll static void restoreResolver() { org.springframework.test.util.ReflectionTestUtils.setField(ErrorMessageLanguage.class,"instance",previousMessageResolver); }
    @BeforeEach void setUp() {
        SecurityContextHolder.clearContext();reset(jwt,users,service);
        mvc=MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean("springSecurityFilterChain",Filter.class)).build();
    }
    private String token(UserRole role,String... permissions) {
        var granted=Arrays.stream(permissions).map(p->Permission.builder().name(p).build()).collect(java.util.stream.Collectors.toSet());
        User u=User.builder().id(10L).email("fixture@example.invalid").fullName("Fixture").role(role).active(true).emailVerified(true)
            .roles(Set.of(Role.builder().id(1L).name("ADMIN").permissions(granted).build())).build();
        when(jwt.getUserId("fixture-access")).thenReturn(10L);when(users.findByIdWithRolesAndPermissions(10L)).thenReturn(Optional.of(u));
        return "Bearer fixture-access";
    }
    private record Route(String method,String path,String body,String permission) { }
    private static final String COMMAND="\"commandId\":\"8615537d-dce2-43f4-8f32-de2638983cb8\",\"expectedStateVersion\":0";
    private static List<Route> adminRoutes() {
        String base="/api/v1/admin/support";
        return List.of(new Route("GET",base+"/conversations",null,"support_read"),new Route("GET",base+"/conversations/1",null,"support_read"),
            new Route("GET",base+"/conversations/1/messages",null,"support_read"),new Route("GET",base+"/conversations/1/events",null,"support_read"),
            new Route("PUT",base+"/conversations/1/read-state","{\"lastReadMessageSeq\":\"0\"}","support_read"),new Route("GET",base+"/summary",null,"support_read"),
            new Route("GET",base+"/assignees",null,"support_manage"),new Route("POST",base+"/conversations/1/messages","{"+COMMAND+",\"content\":\"hello\"}","support_reply"),
            new Route("POST",base+"/conversations/1/claim","{"+COMMAND+"}","support_reply"),
            new Route("POST",base+"/conversations/1/release","{"+COMMAND+",\"reason\":\"handoff\"}","support_manage"),
            new Route("POST",base+"/conversations/1/assign","{"+COMMAND+",\"assignedAdminId\":\"11\",\"reason\":\"handoff\"}","support_manage"),
            new Route("POST",base+"/conversations/1/resolve","{"+COMMAND+",\"expectedLastMessageSeq\":\"1\",\"resolutionSummary\":\"done\"}","support_manage"));
    }
    private MockHttpServletRequestBuilder request(Route route) {
        var r=org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request(org.springframework.http.HttpMethod.valueOf(route.method()),route.path());
        return route.body()==null?r:r.contentType("application/json").content(route.body());
    }
    @TestFactory Stream<DynamicTest> adminRoutesEnforceActualActorAndReadPlusWritePermission() {
        return adminRoutes().stream().flatMap(route->Stream.of(
            DynamicTest.dynamicTest(route.path()+" anonymous",()->mvc.perform(request(route)).andExpect(status().isUnauthorized())),
            DynamicTest.dynamicTest(route.path()+" fake role",()->mvc.perform(request(route).header("Authorization",token(UserRole.EMPLOYER,"support_read","support_reply","support_manage"))).andExpect(status().isForbidden())),
            DynamicTest.dynamicTest(route.path()+" no permission",()->mvc.perform(request(route).header("Authorization",token(UserRole.ADMIN))).andExpect(status().isForbidden())),
            DynamicTest.dynamicTest(route.path()+" correct permissions",()->mvc.perform(request(route).header("Authorization",token(UserRole.ADMIN,"support_read",route.permission()))).andExpect(status().isOk()))));
    }
    @Test void replyOrManageWithoutReadIsRejected() throws Exception {
        mvc.perform(post("/api/v1/admin/support/conversations/1/claim").header("Authorization",token(UserRole.ADMIN,"support_reply")).contentType("application/json").content("{"+COMMAND+"}"))
            .andExpect(status().isForbidden());verifyNoInteractions(service);
    }
    @Test void requesterAllNineRoutesAreRegisteredAndBothRequesterTypesUseSameEntryPoint() throws Exception {
        List<Route> routes=List.of(new Route("GET","/api/v1/support/conversations",null,""),new Route("GET","/api/v1/support/conversations/1",null,""),
            new Route("GET","/api/v1/support/conversations/1/messages",null,""),new Route("GET","/api/v1/support/conversations/1/events",null,""),
            new Route("GET","/api/v1/support/summary",null,""),new Route("PUT","/api/v1/support/conversations/1/read-state","{\"lastReadMessageSeq\":\"0\"}",""),
            new Route("POST","/api/v1/support/conversations","{\"commandId\":\"8615537d-dce2-43f4-8f32-de2638983cb8\",\"subject\":\"Help\",\"category\":\"OTHER\",\"content\":\"Hi\"}",""),
            new Route("POST","/api/v1/support/conversations/1/messages","{"+COMMAND+",\"content\":\"Hi\"}",""),new Route("POST","/api/v1/support/conversations/1/reopen","{"+COMMAND+",\"content\":\"Again\"}",""));
        for(UserRole type:List.of(UserRole.EMPLOYER,UserRole.JOB_SEEKER)) for(Route route:routes) mvc.perform(request(route).header("Authorization",token(type))).andExpect(status().isOk());
    }
    @Test void jsonGuardRejectsSpoofedUnknownDuplicateAndCoercedFieldsWithoutChangingSharedMapper() throws Exception {
        String good="{"+COMMAND+",\"content\":\"hello\"}";
        List<String> bad=List.of(good.replace("\"content\"","\"senderId\":\"99\",\"content\""),good.replace("\"content\":\"hello\"","\"content\":99"),
            good.replace("\"expectedStateVersion\":0","\"expectedStateVersion\":\"0\""),good.replace("\"content\":\"hello\"","\"content\":\"a\",\"content\":\"b\""),
            good+" {}",good.replace("8615537d-dce2-43f4-8f32-de2638983cb8","1-1-1-1-1"),good.replace("\"content\":\"hello\"","\"content\":\"   \""));
        for(String body:bad) mvc.perform(post("/api/v1/support/conversations/1/messages").header("Authorization",token(UserRole.JOB_SEEKER)).contentType("application/json").content(body)).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
        assertFalse(context.getBean(ObjectMapper.class).isEnabled(com.fasterxml.jackson.core.JsonParser.Feature.STRICT_DUPLICATE_DETECTION));
    }
    @Test void registeredRoutesExactlyMatchThe21DesignedOperations() throws Exception {
        var mapper=context.getBean(ObjectMapper.class);
        var design=mapper.readTree(java.nio.file.Files.readString(java.nio.file.Path.of("docs/support-api-design.openapi.json")));
        var expected=new TreeSet<String>();
        design.get("paths").fields().forEachRemaining(path->path.getValue().fieldNames().forEachRemaining(method->expected.add(method.toUpperCase()+" "+path.getKey())));
        var actual=new TreeSet<String>();
        var mappings=context.getBean(org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping.class);
        mappings.getHandlerMethods().forEach((mapping,handler)->{
            if(handler.getBeanType()==SupportAdminController.class||handler.getBeanType()==SupportRequesterController.class)
                for(var method:mapping.getMethodsCondition().getMethods()) for(var path:mapping.getPatternValues()) actual.add(method.name()+" "+path);
        });
        assertEquals(expected,actual);
    }
}
