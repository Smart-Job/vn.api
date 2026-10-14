package org.backend.resume.permissions;

import lombok.Getter;
import org.backend.permission.permissions.AppPermission;

@Getter
public enum ResumePermission implements AppPermission {
    RESUME_TEMPLATE_MANAGE("resume_template_manage"),
    RESUME_ADMIN_READ("resume_admin_read");

    private final String value;

    ResumePermission(String value) {
        this.value = value;
    }
}
