package org.backend.post.permissions;

import lombok.Getter;
import org.backend.permission.permissions.AppPermission;

@Getter
public enum PostPermission implements AppPermission {
    POST_ADMIN_READ("post_admin_read");

    private final String value;

    PostPermission(String value) {
        this.value = value;
    }
}
