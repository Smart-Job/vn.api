package org.backend.user.service;

import org.backend.role.entity.Role;
import org.backend.role.repository.RoleRepository;
import org.backend.role.service.AdminMutationLock;
import org.backend.role.service.AdminRoleIdentity;
import org.backend.permission.repository.PermissionRepository;
import org.backend.user.config.AdminSeedProperties;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.backend.user.repository.UserSettingRepository;
import org.backend.user.service.impl.UserServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.util.HashSet;
import java.util.Optional;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminBootstrapTest {
    private final UserRepository users = mock(UserRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final UserSettingRepository settings = mock(UserSettingRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final AdminMutationLock lock = mock(AdminMutationLock.class);
    private final AdminRoleIdentity identity = mock(AdminRoleIdentity.class);
    private final PermissionRepository permissions = mock(PermissionRepository.class);
    private final AdminSeedProperties properties = new AdminSeedProperties();
    private final UserServiceImpl service = new UserServiceImpl(properties, users, settings, roles, lock, encoder, identity, permissions);

    @BeforeEach void setUp() {
        properties.setEnabled(true); properties.setEmail("bootstrap@example.com"); properties.setPassword("test-password");
        when(identity.reviewedRoleId()).thenReturn(Optional.empty());
        when(permissions.findAll()).thenReturn(List.of());
        when(roles.saveAndFlush(any())).thenAnswer(i -> { Role role = i.getArgument(0); role.setId(42L); return role; });
        when(users.save(any())).thenAnswer(i -> { User user = i.getArgument(0); user.setId(1L); return user; });
    }

    @Test void freshExplicitBootstrapCreatesOrdinaryRoleForLaterDeploymentReview() {
        when(encoder.encode(anyString())).thenReturn("hashed");
        service.seedAdminAccount();
        var created = ArgumentCaptor.forClass(User.class); verify(users).save(created.capture());
        assertEquals(UserRole.ADMIN, created.getValue().getRole());
        assertTrue(created.getValue().isActive()); assertTrue(created.getValue().isEmailVerified());
        assertEquals(42L, created.getValue().getRoles().iterator().next().getId());
        verify(identity, never()).requireValidDeployment();
    }

    @Test void existingAccountNeverRegainsRevokedPrivilegesPasswordOrStatus() {
        User existing = User.builder().id(9L).role(UserRole.ADMIN).roles(new HashSet<>()).active(false).emailVerified(false).password("unchanged").build();
        when(users.findByEmailIgnoreCaseWithRolesAndPermissions(properties.getEmail(), UserRole.ADMIN)).thenReturn(Optional.of(existing));
        service.seedAdminAccount();
        assertTrue(existing.getRoles().isEmpty()); assertFalse(existing.isActive()); assertFalse(existing.isEmailVerified());
        assertEquals("unchanged", existing.getPassword()); verify(users, never()).save(any()); verifyNoInteractions(encoder, roles, identity, permissions);
    }

    @Test void installationWithAdminsDoesNotCreateAdditionalBootstrapAccountOrRoles() {
        when(users.existsByRole(UserRole.ADMIN)).thenReturn(true); service.seedAdminAccount();
        verify(users, never()).save(any()); verifyNoInteractions(roles, identity, permissions);
    }

    @Test void disabledSeedTouchesNothing() {
        properties.setEnabled(false); service.seedAdminAccount();
        verifyNoInteractions(users, roles, settings, encoder, lock, identity, permissions);
    }

    @Test void existingDisplayNameIsNeverAdoptedWithoutReview() {
        when(roles.existsByNameIgnoreCase(Role.SUPER_ADMIN_NAME)).thenReturn(true); service.seedAdminAccount();
        verify(roles, never()).findByNameIgnoreCase(anyString()); verify(roles, never()).saveAndFlush(any()); verify(users, never()).save(any());
    }

    @Test void configuredReviewedRoleIsReusedWithoutAddingGrants() {
        Role reviewed = Role.builder().id(4000L).build();
        when(identity.reviewedRoleId()).thenReturn(Optional.of(4000L)); when(identity.requireBootstrapRole()).thenReturn(reviewed);
        service.seedAdminAccount();
        var created = ArgumentCaptor.forClass(User.class); verify(users).save(created.capture());
        assertEquals(java.util.Set.of(reviewed), created.getValue().getRoles()); verifyNoInteractions(roles, permissions);
    }
}
