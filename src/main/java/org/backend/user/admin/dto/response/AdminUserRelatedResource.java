package org.backend.user.admin.dto.response;

import java.util.Map;

/** Read-only navigation to existing Admin APIs. Endpoints still enforce their own permission. */
public record AdminUserRelatedResource(String method, String path, Map<String,Object> body, String permission) {
    public AdminUserRelatedResource { body=Map.copyOf(body); }
}
