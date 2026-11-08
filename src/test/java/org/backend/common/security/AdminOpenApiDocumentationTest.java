package org.backend.common.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.admin.docs.AdminOpenApiConfiguration;
import org.backend.common.config.OpenApiConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Generates real springdoc JSON against mocked business services; no DB/server is started. */
@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextConfiguration(classes = {AdminApiBoundaryTest.TestConfig.class, AdminOpenApiDocumentationTest.DocsConfig.class})
class AdminOpenApiDocumentationTest {
    private static Object previousMessageResolver;

    @BeforeAll
    static void rememberGlobalMessageResolver() {
        previousMessageResolver = org.springframework.test.util.ReflectionTestUtils.getField(
                org.backend.common.i18n.ErrorMessageLanguage.class, "instance");
    }

    @AfterAll
    static void restoreGlobalMessageResolver() {
        // The generated-docs MVC context must not change standalone tests' i18n state.
        org.springframework.test.util.ReflectionTestUtils.setField(
                org.backend.common.i18n.ErrorMessageLanguage.class, "instance", previousMessageResolver);
    }

    @Configuration
    @EnableAutoConfiguration(exclude = {DataSourceAutoConfiguration.class, RedisAutoConfiguration.class, RedisRepositoriesAutoConfiguration.class})
    @Import({OpenApiConfig.class, AdminOpenApiConfiguration.class})
    static class DocsConfig { }

    @Autowired WebApplicationContext context;
    @Autowired ObjectMapper mapper;

    private JsonNode documentation(String path) throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        String json = mvc.perform(get(path)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(json);
    }

    @Test void everyPublishedAdminActionHasSecurityDescriptionsAndResponseSchemas() throws Exception {
        JsonNode api = documentation("/v3/api-docs/admin");
        assertEquals("bearer", api.path("components").path("securitySchemes").path("bearerAuth").path("scheme").asText());
        var contract = mapper.readTree(Files.readString(Path.of("docs/admin-api-contract.json")));
        var ids = new HashSet<String>();
        int count = 0;
        for (JsonNode endpoint : contract.get("endpoints")) {
            String path = endpoint.get("path").asText(), method = endpoint.get("method").asText().toLowerCase();
            JsonNode operation = api.path("paths").path(path).path(method);
            assertFalse(operation.isMissingNode(), method + " " + path);
            assertFalse(operation.path("summary").asText().isBlank(), path);
            assertTrue(operation.path("description").asText().contains(endpoint.get("permission").asText()), path);
            assertEquals(endpoint.get("permission").asText(), operation.path("x-admin-permission").asText(), path);
            assertFalse(operation.path("tags").isEmpty(), path);
            assertTrue(ids.add(operation.path("operationId").asText()), "Duplicate operationId: " + path);
            assertTrue(operation.path("security").get(0).has("bearerAuth"), path);
            for (String code : new String[]{"200", "401", "403"}) {
                assertFalse(operation.path("responses").path(code).isMissingNode(), code + " " + path);
                assertFalse(operation.path("responses").path(code).path("content").path("application/json").path("schema").isMissingNode(), code + " schema " + path);
            }
            JsonNode unauthorized = resolve(api, operation.path("responses").path("401")
                    .path("content").path("application/json").path("schema"));
            assertTrue(unauthorized.path("properties").has("code"), "Error code missing: " + path);
            JsonNode success = resolve(api, operation.path("responses").path("200").path("content").path("application/json").path("schema"));
            assertTrue(success.path("properties").has("data"), "Generic response schema lost: " + path);
            count++;
        }
        assertEquals(55, count);
        int documentedCount = 0;
        for (JsonNode item : api.path("paths")) documentedCount += item.size();
        assertEquals(55, documentedCount, "Admin group must exclude test probes and shared portal APIs");
        assertFalse(api.path("paths").has("/api/v1/admin/roles"));
        assertFalse(api.path("paths").has("/api/v1/admin/applications/{id}"));
        assertFalse(api.path("paths").has("/api/v1/auth/me"));
        // Useful generated artifact for FE/Bruno comparison; build output is ignored by Git.
        Files.createDirectories(Path.of("target"));
        Files.writeString(Path.of("target/admin-openapi.json"), mapper.writerWithDefaultPrettyPrinter().writeValueAsString(api));
    }

    @Test void dashboardBindingAndWriteConflictsAreDocumented() throws Exception {
        JsonNode api = documentation("/v3/api-docs/admin");
        JsonNode companyStats = api.path("paths").path("/api/v1/admin/dashboard/companies").path("get");
        boolean describedRange = false, describedLimit = false;
        for (JsonNode parameter : companyStats.path("parameters")) {
            if (parameter.path("name").asText().equals("from")) {
                assertEquals("date", parameter.path("schema").path("format").asText());
                describedRange = parameter.path("description").asText().contains("366");
            }
            if (parameter.path("name").asText().equals("pendingLimit")) describedLimit = parameter.path("description").asText().contains("1..20");
        }
        assertTrue(describedRange); assertTrue(describedLimit);
        JsonNode update = api.path("paths").path("/api/v1/admin/users/{userId}/status").path("patch");
        assertTrue(update.path("responses").has("409"));
        assertTrue(update.path("requestBody").path("required").asBoolean());
        JsonNode request = resolve(api, update.path("requestBody").path("content").path("application/json").path("schema"));
        assertTrue(request.path("properties").has("expectedVersion"));
        JsonNode lookup = api.path("paths").path("/api/v1/admin/lookups").path("post");
        assertTrue(lookup.path("responses").has("409"));
    }

    @Test void sharedOperationsKeepTheirOwnDocumentation() throws Exception {
        var controller = new org.springframework.web.method.HandlerMethod(
                new AdminApiBoundaryTest.BoundaryProbe(), AdminApiBoundaryTest.BoundaryProbe.class.getDeclaredMethods()[0]);
        var original = new io.swagger.v3.oas.models.Operation().description("Unrelated operation");
        var result = new AdminOpenApiConfiguration().adminOperationDocumentation().customize(original, controller);
        assertSame(original, result); assertEquals("Unrelated operation", result.getDescription());
        assertNull(result.getExtensions());
    }

    @Test void compactAndUnwrappedResponsesMatchTheCurrentAdminContract() throws Exception {
        JsonNode schemas = documentation("/v3/api-docs/admin").path("components").path("schemas");
        JsonNode user = schemas.path("AdminUserOverviewResponse").path("properties");
        assertTrue(user.has("userId"));
        for (String field : new String[]{"user", "resumeCount", "submittedApplicationCount", "receivedApplicationCount"})
            assertFalse(user.has(field), field);
        JsonNode company = schemas.path("AdminCompanyOverviewSummary").path("properties");
        assertTrue(company.has("companyId")); assertFalse(company.has("company")); assertFalse(company.has("applicationCount"));
        JsonNode dossier = schemas.path("AdminCompanyVerificationDossierResponse").path("properties");
        assertTrue(dossier.has("verificationRequest")); assertFalse(dossier.has("histories"));
        JsonNode template = schemas.path("AdminResumeTemplateResponse").path("properties");
        assertTrue(template.has("templateHtml")); assertTrue(template.has("version")); assertFalse(template.has("template"));
    }

    private JsonNode resolve(JsonNode api, JsonNode schema) {
        if (schema.has("$ref")) return api.at(schema.get("$ref").asText().substring(1));
        return schema;
    }
}
