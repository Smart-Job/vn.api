package org.backend.common.security;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.MethodParameter;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ValueConstants;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.lang.annotation.Annotation;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Reviewed snapshot of the registered HTTP mappings, bindings and JSON DTO properties. */
final class AdminApiContract {
    private static final Path CONTRACT = Path.of("docs/admin-api-contract.json");
    private static final Pattern AUTHORITY = Pattern.compile("hasAuthority\\('([^']+)'\\)");

    record Endpoint(String method, String path, String permission, String handler,
                    List<Map<String, Object>> parameters, String responseDataType) {
        String id() { return method + " " + path; }
        String bodyType() {
            return parameters.stream().filter(p -> p.get("in").equals("body"))
                    .map(p -> p.get("type").toString()).findFirst().orElse(null);
        }
    }

    static List<Endpoint> endpoints(RequestMappingHandlerMapping mappings) {
        List<Endpoint> result = new ArrayList<>();
        mappings.getHandlerMethods().forEach((mapping, handler) -> {
            // Probe is a test-only endpoint without method security, used to test future route coverage.
            if (handler.getBeanType() == AdminApiBoundaryTest.BoundaryProbe.class) return;
            for (String path : mapping.getPatternValues()) {
                if (!path.startsWith("/api/v1/admin/")) continue;
                String permission = permission(handler);
                for (var method : mapping.getMethodsCondition().getMethods()) {
                    String response = new ObjectMapper().constructType(handler.getMethod().getGenericReturnType())
                            .containedType(0).containedType(0).toCanonical();
                    result.add(new Endpoint(method.name(), path, permission,
                            handler.getBeanType().getName() + "#" + handler.getMethod().getName(),
                            parameters(handler), response));
                }
            }
        });
        result.sort(Comparator.comparing(Endpoint::id));
        return result;
    }

    private static String permission(HandlerMethod handler) {
        PreAuthorize security = AnnotatedElementUtils.findMergedAnnotation(handler.getMethod(), PreAuthorize.class);
        if (security == null) security = AnnotatedElementUtils.findMergedAnnotation(handler.getBeanType(), PreAuthorize.class);
        assertNotNull(security, "Admin handler must declare its permission: " + handler);
        var matcher = AUTHORITY.matcher(security.value());
        assertTrue(matcher.matches(), "Review and describe the permission expression: " + handler);
        return matcher.group(1);
    }

    private static List<Map<String, Object>> parameters(HandlerMethod handler) {
        List<Map<String, Object>> parameters = new ArrayList<>();
        for (MethodParameter parameter : handler.getMethodParameters()) {
            parameter.initParameterNameDiscovery(new DefaultParameterNameDiscoverer());
            Map<String, Object> item = new LinkedHashMap<>();
            RequestParam query = parameter.getParameterAnnotation(RequestParam.class);
            PathVariable path = parameter.getParameterAnnotation(PathVariable.class);
            RequestBody body = parameter.getParameterAnnotation(RequestBody.class);
            if (body != null) {
                item.put("in", "body");
                item.put("required", body.required());
                item.put("validated", parameter.hasParameterAnnotation(Valid.class));
            } else if (query != null) {
                item.put("in", "query");
                item.put("name", query.name().isEmpty() ? parameter.getParameterName() : query.name());
                boolean hasDefault = !ValueConstants.DEFAULT_NONE.equals(query.defaultValue());
                item.put("required", query.required() && !hasDefault);
                if (hasDefault) item.put("default", query.defaultValue());
            } else if (path != null) {
                item.put("in", "path");
                item.put("name", path.name().isEmpty() ? parameter.getParameterName() : path.name());
                item.put("required", path.required());
            } else {
                fail("Describe this Admin parameter before accepting the contract: " + parameter);
            }
            item.put("type", new ObjectMapper().constructType(parameter.getGenericParameterType()).toCanonical());
            parameters.add(item);
        }
        return parameters;
    }

    static void verify(ObjectMapper mapper, RequestMappingHandlerMapping mappings) throws Exception {
        List<Endpoint> endpoints = endpoints(mappings);
        assertEveryAdminControllerIsLoaded(mappings);
        assertEquals(39, endpoints.size(), "Review the published inventory when adding/removing an action");
        Map<String, Object> actual = new LinkedHashMap<>();
        actual.put("contractVersion", "ADMIN-SCOPE-STEP-3-ADMIN-ONLY");
        actual.put("actor", "ADMIN (CurrentUserPrincipal.role, not a granted role name)");
        actual.put("endpoints", endpoints);
        Map<String, Object> schemas = new TreeMap<>();
        for (Endpoint endpoint : endpoints) {
            describe(mapper.getTypeFactory().constructFromCanonical(endpoint.responseDataType()), mapper, schemas);
            for (var parameter : endpoint.parameters()) {
                describe(mapper.getTypeFactory().constructFromCanonical(parameter.get("type").toString()), mapper, schemas);
            }
        }
        actual.put("jsonTypes", schemas);
        if (Boolean.getBoolean("admin.contract.update")) {
            Files.writeString(CONTRACT, mapper.writerWithDefaultPrettyPrinter().writeValueAsString(actual) + "\n");
        }
        assertTrue(Files.exists(CONTRACT), "Missing reviewed Admin API contract: " + CONTRACT);
        assertEquals(mapper.readTree(Files.readString(CONTRACT)), mapper.valueToTree(actual),
                "Admin API contract changed. Review the compatibility impact before updating the snapshot.");
    }

    private static void assertEveryAdminControllerIsLoaded(RequestMappingHandlerMapping mappings) throws Exception {
        Set<Class<?>> registered = new HashSet<>();
        mappings.getHandlerMethods().values().forEach(handler -> registered.add(handler.getBeanType()));
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        for (var bean : scanner.findCandidateComponents("org.backend")) {
            Class<?> controller = Class.forName(bean.getBeanClassName());
            RequestMapping base = AnnotatedElementUtils.findMergedAnnotation(controller, RequestMapping.class);
            String[] prefixes = base == null || base.value().length == 0 ? new String[]{""} : base.value();
            for (var method : controller.getDeclaredMethods()) {
                RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
                if (mapping == null) continue;
                String[] paths = mapping.value().length == 0 ? new String[]{""} : mapping.value();
                for (String prefix : prefixes) for (String path : paths) {
                    String route = prefix + path;
                    if (route.equals("/api/v1/admin") || route.startsWith("/api/v1/admin/")) {
                        assertTrue(registered.contains(controller), "Include new Admin controller in the boundary suite: " + controller);
                    }
                }
            }
        }
    }

    private static void describe(JavaType type, ObjectMapper mapper, Map<String, Object> schemas) throws Exception {
        if (type == null) return;
        for (int i = 0; i < type.containedTypeCount(); i++) describe(type.containedType(i), mapper, schemas);
        Class<?> raw = type.getRawClass();
        if (!raw.getName().startsWith("org.backend.") || schemas.containsKey(type.toCanonical())) return;
        Map<String, Object> schema = new LinkedHashMap<>();
        schemas.put(type.toCanonical(), schema);
        if (raw.isEnum()) {
            schema.put("values", Arrays.stream(raw.getEnumConstants()).map(Object::toString).toList());
            return;
        }
        Map<String, String> properties = new TreeMap<>();
        for (var property : mapper.getSerializationConfig().introspect(type).findProperties()) {
            JavaType propertyType = property.getPrimaryType();
            describe(propertyType, mapper, schemas);
            var unwrapped = property.getPrimaryMember().getAnnotation(com.fasterxml.jackson.annotation.JsonUnwrapped.class);
            if (unwrapped != null && unwrapped.enabled()) {
                @SuppressWarnings("unchecked")
                Map<String, String> flat = (Map<String, String>) ((Map<?, ?>) schemas.get(propertyType.toCanonical())).get("properties");
                flat.forEach((name, value) -> {
                    String key = unwrapped.prefix() + name + unwrapped.suffix();
                    assertNull(properties.put(key, value), "Duplicate flattened JSON property: " + key);
                });
            } else properties.put(property.getName(), propertyType.toCanonical());
        }
        schema.put("properties", properties);
        Map<String, List<String>> constraints = new TreeMap<>();
        for (Class<?> current = raw; current != Object.class && current != null; current = current.getSuperclass()) {
            for (var field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) continue;
                List<String> validation = new ArrayList<>();
                for (Annotation annotation : field.getAnnotations()) {
                    if (!annotation.annotationType().getPackageName().startsWith("jakarta.validation")) continue;
                    List<String> attributes = new ArrayList<>();
                    for (var attribute : annotation.annotationType().getDeclaredMethods()) {
                        if (Set.of("message", "groups", "payload").contains(attribute.getName())) continue;
                        attributes.add(attribute.getName() + "=" + mapper.valueToTree(attribute.invoke(annotation)));
                    }
                    Collections.sort(attributes);
                    validation.add(annotation.annotationType().getSimpleName() + attributes);
                }
                Collections.sort(validation);
                if (!validation.isEmpty()) constraints.put(field.getName(), validation);
            }
        }
        if (!constraints.isEmpty()) schema.put("fieldValidation", constraints);
    }
}
