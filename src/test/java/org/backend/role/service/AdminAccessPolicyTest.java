package org.backend.role.service;

import org.backend.common.exception.ForbiddenException;
import org.backend.permission.entity.Permission;
import org.backend.role.entity.Role;
import org.backend.role.repository.RoleRepository;
import org.backend.company.permissions.CompanyPermission;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminAccessPolicyTest {
    private final AdminMutationLock lock = mock(AdminMutationLock.class);
    private final UserService userService = mock(UserService.class);
    private final UserRepository users = mock(UserRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);

    @Test
    void companyReviewDoesNotDependOnSuperAdminRecoveryConfiguration() {
        User reviewer = User.builder()
                .id(21L)
                .role(UserRole.ADMIN)
                .active(true)
                .emailVerified(true)
                .roles(Set.of(Role.builder().permissions(Set.of(Permission.builder()
                        .name(CompanyPermission.COMPANY_VERIFICATION_REVIEW.getValue()).build())).build()))
                .build();
        when(userService.getCurrentUserLogin()).thenReturn(reviewer);
        AdminAccessPolicy access = new AdminAccessPolicy(lock, userService, users,
                new AdminRoleIdentity(roles, users, ""));

        assertSame(reviewer, access.beginMutation(CompanyPermission.COMPANY_VERIFICATION_REVIEW));
        verifyNoInteractions(lock, roles, users);
    }

    @Test
    void roleAndAdminAccountWritesStillRequireRecoveryConfigurationAndLock() {
        AdminAccessPolicy access = new AdminAccessPolicy(lock, userService, users,
                new AdminRoleIdentity(roles, users, ""));

        assertThrows(ForbiddenException.class,
                () -> access.beginProtectedMutation(CompanyPermission.COMPANY_VERIFICATION_REVIEW));
        verify(lock).acquire();
        verifyNoInteractions(userService);
    }
}
