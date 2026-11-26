package org.backend.role.service;

import lombok.extern.slf4j.Slf4j;
import org.backend.common.exception.ForbiddenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Validates deployment configuration; existing roles and grants are never seeded or reset. */
@Slf4j
@Service
public class AdminRoleTemplateSeeder {
    private final AdminRoleIdentity identity;

    public AdminRoleTemplateSeeder(AdminRoleIdentity identity) {
        this.identity = identity;
    }

    @Transactional(readOnly = true)
    public void seedRoles() {
        try {
            identity.requireValidDeployment();
        } catch (ForbiddenException unconfigured) {
            log.warn("Admin mutations are disabled until APP_ADMIN_SUPER_ROLE_ID identifies a reviewed role with recovery grants and an available Admin holder. Other APIs continue to run.");
        }
    }
}
