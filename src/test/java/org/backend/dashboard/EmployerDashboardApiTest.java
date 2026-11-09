package org.backend.dashboard;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.backend.common.config.OpenApiConfig;
import org.backend.common.exception.GlobalExceptionHandler;
import org.backend.common.i18n.ErrorMessageLanguage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextConfiguration(classes=EmployerDashboardApiTest.Config.class)
class EmployerDashboardApiTest {
    @Configuration
    @EnableWebMvc
    @EnableMethodSecurity
    @EnableAutoConfiguration(exclude={DataSourceAutoConfiguration.class,RedisAutoConfiguration.class,RedisRepositoriesAutoConfiguration.class})
    @Import({EmployerDashboardController.class,AdminDashboardController.class,OpenApiConfig.class})
    static class Config {
        @Bean EmployerDashboardService overview(){return mock(EmployerDashboardService.class);}
        @Bean EmployerDashboardReadService details(){return mock(EmployerDashboardReadService.class);}
        @Bean AdminDashboardService admin(){return mock(AdminDashboardService.class);}
        @Bean GlobalExceptionHandler errors(){return new GlobalExceptionHandler(mock(ErrorMessageLanguage.class));}
    }
    @Autowired WebApplicationContext context;
    @Autowired ObjectMapper mapper;
    @Autowired EmployerDashboardReadService details;

    @Test void employerRoutesBindFiltersAndRejectOtherRoles() throws Exception {
        var mvc=MockMvcBuilders.webAppContextSetup(context).build();
        try {
            SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                    "requester","",List.of(new SimpleGrantedAuthority("ROLE_JOB_SEEKER"))));
            mvc.perform(get("/api/v1/employer/dashboard/tasks")).andExpect(status().isForbidden());
            verifyNoInteractions(details);
            SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                    "employer","",List.of(new SimpleGrantedAuthority("ROLE_EMPLOYER"))));
            mvc.perform(get("/api/v1/employer/dashboard/tasks").param("previewLimit","3")).andExpect(status().isOk());
            verify(details).tasks(3);
            mvc.perform(get("/api/v1/employer/dashboard/applications").param("from","2026-10-01")
                    .param("to","2026-10-31").param("postId","42").param("recruitmentRound","2")).andExpect(status().isOk());
            verify(details).applications(java.time.LocalDate.of(2026,10,1),java.time.LocalDate.of(2026,10,31),
                    DashboardPeriod.GroupBy.DAY,42L,2);
            mvc.perform(get("/api/v1/employer/dashboard/posts").param("postId","42")
                    .param("recruitmentRound","1").param("page","0").param("size","10")).andExpect(status().isOk());
            verify(details).performance(42L,1,0,10);
        } finally {SecurityContextHolder.clearContext();}
    }

    @Test void swaggerContainsAllThreeRoutesAndUsefulSchemas() throws Exception {
        var mvc=MockMvcBuilders.webAppContextSetup(context).build();
        var text=mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var json=mapper.readTree(text);
        for(String route:List.of("overview","tasks","applications","posts"))
            assertTrue(json.path("paths").path("/api/v1/employer/dashboard/"+route).has("get"),route);
        assertTrue(json.path("components").path("schemas").path("EmployerDashboardPostPerformance").path("properties").has("round"));
        assertTrue(json.path("components").path("schemas").path("EmployerDashboardApplications").path("properties").has("series"));
        Files.createDirectories(Path.of("target"));
        Files.writeString(Path.of("target/employer-dashboard-openapi.json"),text);
    }
}
