package org.backend.admin.docs;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.*;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springdoc.core.models.GroupedOpenApi;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Documentation only. Shared User/Employer/Auth/File operations are never customized. */
@Configuration
public class AdminOpenApiConfiguration {
    private static final Pattern AUTHORITY = Pattern.compile("hasAuthority\\('([^']+)'\\)");

    static boolean isAdminController(Class<?> controller) {
        var mapping = AnnotatedElementUtils.findMergedAnnotation(controller, RequestMapping.class);
        if (mapping != null && Arrays.stream(mapping.value()).anyMatch(AdminOpenApiConfiguration::isAdminPath)) {
            return true;
        }
        // The mixed support stream controller has Admin and requester routes on methods, not a class path.
        // Require its explicit OpenAPI tag so method-only test probes remain outside the Admin group.
        var tag = AnnotatedElementUtils.findMergedAnnotation(controller, Tag.class);
        if (tag == null || !"Support - Realtime".equals(tag.name())) {
            return false;
        }
        return Arrays.stream(controller.getDeclaredMethods())
                .map(method -> AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class))
                .filter(java.util.Objects::nonNull)
                .flatMap(methodMapping -> Arrays.stream(methodMapping.value()))
                .anyMatch(AdminOpenApiConfiguration::isAdminPath);
    }

    private static boolean isAdminPath(String path) {
        return path.startsWith("/api/v1/admin/");
    }

    @Bean
    GroupedOpenApi adminOpenApi() {
        return GroupedOpenApi.builder().group("admin").displayName("Backend Admin")
                .pathsToMatch("/api/v1/admin/**")
                .addOpenApiMethodFilter(method -> isAdminController(method.getDeclaringClass()))
                .addOperationCustomizer(adminOperationDocumentation())
                .build();
    }

    @Bean
    public OperationCustomizer adminOperationDocumentation() {
        return (operation, handler) -> {
            if (!isAdminController(handler.getBeanType())) return operation;
            var guard = AnnotatedElementUtils.findMergedAnnotation(handler.getMethod(), PreAuthorize.class);
            if (guard == null) guard = AnnotatedElementUtils.findMergedAnnotation(handler.getBeanType(), PreAuthorize.class);
            if (guard == null) return operation;
            var match = AUTHORITY.matcher(guard.value());
            var permissions = new LinkedHashSet<String>();
            while (match.find()) permissions.add(match.group(1));
            String expression = match.replaceAll("A").replaceAll("[\\s()]", "");
            if (permissions.isEmpty() || !expression.matches("A(?:(?:and|or)A)*")) return operation;
            operation.setOperationId(handler.getBeanType().getSimpleName() + "_" + handler.getMethod().getName());
            String description = operation.getDescription() == null ? "" : operation.getDescription();
            String authorization = permissions.size() == 1
                    ? "Requires an active ADMIN account and permission `" + permissions.iterator().next() + "`."
                    : "Requires an active ADMIN account and authorization expression `" + guard.value() + "`."
                    + " The listed permissions are `" + String.join("`, `", permissions) + "`.";
            boolean eventStream = SseEmitter.class.isAssignableFrom(handler.getMethod().getReturnType())
                    || handler.getMethod().getGenericReturnType().getTypeName().contains(SseEmitter.class.getName());
            operation.setDescription(description + "\n\n" + authorization
                    + (eventStream
                    ? " Use an access token, not a refresh token. This endpoint streams SSE invalidations; fetch REST resources to read current state."
                    : " Use an access token, not a refresh token. JSON responses use success/statusCode/code/message/data; null fields may be omitted."));
            if (permissions.size() == 1) {
                operation.addExtension("x-admin-permission", permissions.iterator().next());
            } else {
                operation.addExtension("x-admin-permissions", List.copyOf(permissions));
                operation.addExtension("x-admin-authorization-expression", guard.value());
            }
            operation.setSecurity(java.util.List.of(new SecurityRequirement().addList("bearerAuth")));
            if (operation.getResponses() == null) operation.setResponses(new ApiResponses());
            // These handlers return JSON envelopes; keep springdoc's inferred generic schema.
            if (!eventStream) {
                operation.getResponses().values().forEach(response -> {
                    if (response.getContent() != null && response.getContent().containsKey("*/*")
                            && !response.getContent().containsKey("application/json")) {
                        var media = response.getContent().remove("*/*");
                        response.getContent().addMediaType("application/json", media);
                    }
                });
            }
            addError(operation, "401", "Missing, expired or invalid access token.");
            addError(operation, "403", "Caller is not an active Admin or lacks the required permission/target scope.");
            if (handler.getMethod().getParameterCount() > 0)
                addError(operation, "400", "Invalid request body, enum, date range or pagination.");
            var mapping = AnnotatedElementUtils.findMergedAnnotation(handler.getMethod(), RequestMapping.class);
            boolean mutation = mapping != null && Arrays.stream(mapping.method())
                    .anyMatch(m -> m != org.springframework.web.bind.annotation.RequestMethod.GET)
                    && !handler.getMethod().getName().toLowerCase().contains("search");
            if (mutation) addError(operation, "409", "State/version conflict. Reload the relevant detail and review before retrying; never overwrite using a stale version.");
            boolean resourcePath = mapping != null && Arrays.stream(mapping.value()).anyMatch(p -> p.contains("{"));
            if (resourcePath && !handler.getMethod().getName().equals("statusHistories"))
                addError(operation, "404", "Resource not found or not available in the caller's scope.");
            documentQuery(operation, handler);
            return operation;
        };
    }

    private static void addError(Operation operation, String code, String description) {
        ApiResponse response = operation.getResponses().get(code);
        if (response == null) {
            response = new ApiResponse().description(description);
            operation.getResponses().addApiResponse(code, response);
        }
        if (response.getContent() == null || response.getContent().isEmpty()) {
            String errorCode = switch (code) {
                case "400" -> "COMMON_BAD_REQUEST";
                case "401" -> "COMMON_UNAUTHORIZED";
                case "403" -> "COMMON_FORBIDDEN";
                case "404" -> "COMMON_RESOURCE_NOT_FOUND";
                case "409" -> "COMMON_CONFLICT";
                default -> "COMMON_INTERNAL_SERVER_ERROR";
            };
            var schema = new ObjectSchema().addProperty("success", new BooleanSchema().example(false))
                    .addProperty("statusCode", new IntegerSchema().example(Integer.valueOf(code)))
                    .addProperty("code", new StringSchema().example(errorCode))
                    .addProperty("message", new StringSchema())
                    .addProperty("errors", new ArraySchema().items(new StringSchema()))
                    .addProperty("data", new ObjectSchema().description("Optional error detail; omitted when absent."));
            response.setContent(new Content().addMediaType("application/json", new MediaType().schema(schema)
                    .example(Map.of("success", false, "statusCode", Integer.valueOf(code), "code", errorCode, "message", description))));
        }
    }

    private static void documentQuery(Operation operation, HandlerMethod handler) {
        if (operation.getParameters() == null) return;
        boolean dashboard = handler.getBeanType().getName().startsWith("org.backend.dashboard.");
        for (var parameter : operation.getParameters()) {
            if (!"query".equals(parameter.getIn())) continue;
            String description = switch (parameter.getName()) {
                case "from", "to" -> dashboard
                        ? "Inclusive date YYYY-MM-DD in Asia/Ho_Chi_Minh. Defaults to the last 30 days ending today; ordered range at most 366 days; future dates are rejected. Only newInPeriod/series use this range; totals, current statuses and queues are current."
                        : "ISO-8601 instant with timezone, for example 2026-10-01T00:00:00Z. Audit range endpoints are inclusive.";
                case "groupBy" -> "DAY or MONTH. Buckets use Vietnam time, include empty buckets and clip the first/last bucket to the requested range.";
                case "pendingLimit" -> "Number of oldest pending items returned; 1..20, default 5. Queue counts are not restricted to the selected creation period.";
                case "page" -> "Zero-based page index. See the operation description for validation/clamping.";
                case "size" -> "Page size, maximum 100. See the operation description for validation/clamping.";
                case "createdFrom", "lastLoginFrom" -> "Inclusive ISO-8601 instant with timezone.";
                case "createdTo", "lastLoginTo" -> "Exclusive ISO-8601 instant with timezone.";
                case "sortDirection" -> "asc or desc; unrecognized values use desc.";
                default -> null;
            };
            if (description != null && (parameter.getDescription() == null || parameter.getDescription().isBlank()))
                parameter.setDescription(description);
        }
    }
}
