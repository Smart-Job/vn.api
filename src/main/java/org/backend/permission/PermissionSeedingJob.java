package org.backend.permission;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.application.permissions.ApplicationPermission;
import org.backend.company.permissions.CompanyPermission;
import org.backend.permission.entity.Permission;
import org.backend.permission.permissions.AppPermission;
import org.backend.permission.permissions.PermissionPermission;
import org.backend.permission.permissions.UserPermission;
import org.backend.permission.repository.PermissionRepository;
import org.backend.post.permissions.PostPermission;
import org.backend.role.permissions.RolePermission;
import org.backend.role.service.AdminMutationLock;
import org.backend.resume.permissions.ResumePermission;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.stream.Stream;

@Slf4j
@Service
@RequiredArgsConstructor
public class PermissionSeedingJob {

    private final PermissionRepository permissionRepository;
    private final AdminMutationLock adminMutationLock;

    @Transactional
    public void seedPermissions() {
        adminMutationLock.acquire();
        for (AppPermission permission : getAllPermissions()) {
            createPermissionIfMissing(permission.getValue());
        }
    }

    private void createPermissionIfMissing(String name) {
        if (permissionRepository.existsByName(name)) {
            return;
        }

        permissionRepository.save(Permission.builder()
                .name(name)
                .description(name)
                .build());
        log.info("Permission created: {}", name);
    }

    private AppPermission[] getAllPermissions() {
        return Stream.of(
                        Arrays.stream(UserPermission.values()),
                        Arrays.stream(RolePermission.values()),
                        Arrays.stream(org.backend.audit.AuditPermission.values()),
                        Arrays.stream(PermissionPermission.values()),
                        Arrays.stream(CompanyPermission.values()),
                        Arrays.stream(ResumePermission.values()),
                        Arrays.stream(ApplicationPermission.values()),
                        Arrays.stream(org.backend.lookup.permissions.LookupPermission.values()),
                        Arrays.stream(PostPermission.values()),
                        Arrays.stream(org.backend.payment.permissions.PaymentPermission.values()))
                .flatMap(stream -> stream)
                .toArray(AppPermission[]::new);
    }
}
