package org.backend.role.service;

import org.backend.common.exception.ForbiddenException;
import org.backend.common.exception.ConflictException;
import org.backend.permission.entity.Permission;
import org.backend.role.entity.Role;
import org.backend.role.repository.RoleRepository;
import org.backend.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminRoleIdentityTest {
    private final RoleRepository roles = mock(RoleRepository.class);
    private final UserRepository users = mock(UserRepository.class);

    @Test void unconfiguredRoleNeverAcquiresTrustFromNameOrIdOne() {
        AdminRoleIdentity identity = new AdminRoleIdentity(roles, users, "");
        assertFalse(identity.isSuperAdminRole(Role.builder().id(1L).name("Super Admin").build()));
        assertThrows(ForbiddenException.class, identity::requireValidDeployment);
        verifyNoInteractions(roles, users);
    }

    @Test void explicitReviewedIdUsesExistingJoinsAndDoesNotGrantPermissions() {
        AdminRoleIdentity identity = new AdminRoleIdentity(roles, users, "4000");
        Role role = reviewedRole();
        when(roles.findByIdWithPermissions(4000L)).thenReturn(Optional.of(role));
        when(users.countAvailableAdminsByRoleId(4000L, -1L)).thenReturn(1L);
        assertEquals(4000L, identity.requireValidDeployment());
        assertTrue(identity.isSuperAdminRole(role));
        assertFalse(identity.isSuperAdminRole(Role.builder().id(1L).name("Super Admin").build()));
        verify(roles, never()).save(any());
        verify(users, never()).save(any());
    }

    @Test void remainingAdminActionsDoNotRequirePermissionsForRetiredRoleManagementApis() {
        AdminRoleIdentity identity = new AdminRoleIdentity(roles, users, "4000");
        Role role = reviewedRole();
        assertEquals(Set.of("internal_user_read", "internal_user_status_update"),
                role.getPermissions().stream().map(Permission::getName).collect(Collectors.toSet()));
        when(roles.findByIdWithPermissions(4000L)).thenReturn(Optional.of(role));
        when(users.countAvailableAdminsByRoleId(4000L, -1L)).thenReturn(1L);

        assertEquals(4000L, identity.requireValidDeployment());
        verify(roles, never()).save(any());
        verify(users, never()).save(any());
    }

    @Test void invalidHolderDefaultAndMissingRecoveryEachDisableMutation() {
        AdminRoleIdentity identity = new AdminRoleIdentity(roles, users, "4000");
        Role role = reviewedRole();
        when(roles.findByIdWithPermissions(4000L)).thenReturn(Optional.of(role));
        assertThrows(ForbiddenException.class, identity::requireValidDeployment);
        when(users.countAvailableAdminsByRoleId(4000L, -1L)).thenReturn(1L);
        when(users.countNonAdminHoldersByRoleId(4000L)).thenReturn(1L);
        assertThrows(ForbiddenException.class, identity::requireValidDeployment);
        when(users.countNonAdminHoldersByRoleId(4000L)).thenReturn(0L);
        role.setDefaultRole(true);
        assertThrows(ForbiddenException.class, identity::requireValidDeployment);
        role.setDefaultRole(false); role.getPermissions().clear();
        assertThrows(ForbiddenException.class, identity::requireValidDeployment);
    }

    @Test void roleWithoutAccountUnlockPermissionCannotBeTrustedOrSavedAsSuperAdmin() {
        AdminRoleIdentity identity = new AdminRoleIdentity(roles, users, "4000");
        Role role = reviewedRole();
        role.getPermissions().removeIf(permission -> "internal_user_status_update".equals(permission.getName()));
        when(roles.findByIdWithPermissions(4000L)).thenReturn(Optional.of(role));

        assertThrows(ForbiddenException.class, identity::requireBootstrapRole);
        assertThrows(ForbiddenException.class, identity::requireValidDeployment);
        assertNull(identity.systemCode(role));

        AdminAccessPolicy access = new AdminAccessPolicy(mock(AdminMutationLock.class),
                mock(org.backend.user.service.UserService.class), users, identity);
        assertThrows(ConflictException.class, () -> access.requireRecoveryPermissions(role.getPermissions()));
        verifyNoInteractions(users);
        verify(roles, never()).save(any());
    }

    private Role reviewedRole() {
        return Role.builder().id(4000L).name("Reviewed deployment role")
                .permissions(AdminRecoveryPermissions.REQUIRED.stream()
                        .map(name -> Permission.builder().name(name).build()).collect(Collectors.toCollection(HashSet::new))).build();
    }
}
