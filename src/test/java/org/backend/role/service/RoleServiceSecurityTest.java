package org.backend.role.service;

import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ForbiddenException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.permission.entity.Permission;
import org.backend.permission.repository.PermissionRepository;
import org.backend.role.dto.request.CreateRoleRequest;
import org.backend.role.dto.request.UpdateRoleRequest;
import org.backend.role.entity.Role;
import org.backend.role.enums.SystemRoleCode;
import org.backend.role.service.AdminMutationLock;
import org.backend.role.repository.RoleRepository;
import org.backend.role.service.impl.RoleServiceImpl;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RoleServiceSecurityTest {

    private final RoleRepository roles = mock(RoleRepository.class);
    private final PermissionRepository permissions = mock(PermissionRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final UserService userService = mock(UserService.class);
    private final AdminMutationLock mutationLock = mock(AdminMutationLock.class);
    private final Map<Long, Role> storedRoles = new HashMap<>();
    private final Map<Long, Permission> storedPermissions = new HashMap<>();
    private RoleServiceImpl service;
    private User actor;
    private User recipient;
    private Role operatorRole;
    private Role superRole;
    private Role safeRole;
    private Role higherRole;
    private Permission readCompany;
    private Permission reviewCompany;

    @BeforeEach
    void setUp() {
        service = new RoleServiceImpl(roles, permissions, users, new AdminAccessPolicy(mutationLock, userService, users, new AdminRoleIdentity(roles, users, "1")), mock(org.backend.audit.AdminAuditService.class),
                mock(org.backend.user.admin.service.AdminUserState.class),mock(jakarta.persistence.EntityManager.class));
        AdminAccessPolicy.RECOVERY_PERMISSIONS.forEach(this::permission);
        Set<Permission> managementPermissions = new HashSet<>();
        for (String name : List.of("internal_user_assign_role", "internal_user_remove_role",
                "role_create", "role_update", "role_delete", "role_assign_permission", "role_unassign_permission")) {
            managementPermissions.add(permission(name));
        }
        readCompany = permission("company_verification_read");
        reviewCompany = permission("company_verification_review");
        managementPermissions.add(readCompany);
        superRole = role(1L, Role.SUPER_ADMIN_NAME, new HashSet<>(storedPermissions.values()), SystemRoleCode.SUPER_ADMIN);
        operatorRole = role(10L, "Role operator", managementPermissions);
        safeRole = role(20L, "Company reader", Set.of(readCompany));
        higherRole = role(21L, "Company reviewer", Set.of(reviewCompany));
        actor = admin(100L, Set.of(operatorRole));
        recipient = admin(200L, Set.of());

        when(users.countAvailableAdminsByRoleId(1L, -1L)).thenReturn(1L);
        when(userService.getCurrentUserLogin()).thenAnswer(invocation -> actor);
        when(users.findByIdWithRolesAndPermissions(anyLong())).thenAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            return id.equals(actor.getId()) ? Optional.of(actor)
                    : id.equals(recipient.getId()) ? Optional.of(recipient) : Optional.empty();
        });
        when(roles.findByIdWithPermissions(anyLong())).thenAnswer(invocation ->
                Optional.ofNullable(storedRoles.get(invocation.getArgument(0))));
        when(roles.findById(anyLong())).thenAnswer(invocation ->
                Optional.ofNullable(storedRoles.get(invocation.getArgument(0))));
        when(roles.findAllByIdWithPermissions(anyCollection())).thenAnswer(invocation ->
                ((Set<Long>) invocation.getArgument(0)).stream().filter(storedRoles::containsKey)
                        .map(storedRoles::get).toList());
        when(permissions.findAllById(any())).thenAnswer(invocation ->
                ((Set<Long>) invocation.getArgument(0)).stream().filter(storedPermissions::containsKey)
                        .map(storedPermissions::get).toList());
        when(roles.save(any(Role.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(users.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void ordinaryAdminCannotAssignSuperAdminToSelfOrAnotherUser(boolean self) {
        User target = self ? actor : recipient;

        assertDenied(() -> service.assignRolesToUser(target.getId(), Set.of(superRole.getId())));

        assertFalse(target.getRoles().contains(superRole));
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void unconfiguredIdentityKeepsAuthorizedReadsAvailableAndRejectsMutations() {
        operatorRole.getPermissions().add(permission("role_read"));
        var unconfigured = new RoleServiceImpl(roles, permissions, users,
                new AdminAccessPolicy(mutationLock, userService, users, new AdminRoleIdentity(roles, users, "")),
                mock(org.backend.audit.AdminAuditService.class), mock(org.backend.user.admin.service.AdminUserState.class),mock(jakarta.persistence.EntityManager.class));
        assertDoesNotThrow(unconfigured::getAllRoles);
        assertThrows(ForbiddenException.class, () -> unconfigured.createRole(createRequest("New role", Set.of())));
        verify(roles, never()).save(any());
    }

    @Test
    void changingDefaultRoleCannotChangeRolesOutsideActorPermissionScope() {
        higherRole.setDefaultRole(true);
        when(roles.findAllWithPermissions()).thenReturn(List.of(higherRole));
        var request = createRequest("New default", Set.of(readCompany.getId()));
        request.setDefaultRole(true);
        assertDenied(() -> service.createRole(request));
        assertTrue(higherRole.isDefaultRole());
        verify(roles, never()).save(any());
    }

    @Test
    void cannotAssignHigherPermissionsThroughAnOrdinaryRole() {
        assertDenied(() -> service.assignRolesToUser(actor.getId(), Set.of(safeRole.getId(), higherRole.getId())));

        assertEquals(Set.of(operatorRole), actor.getRoles());
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void cannotCreateRoleWithPermissionsNotHeldByActor() {
        assertDenied(() -> service.createRole(createRequest("New reviewer", Set.of(reviewCompany.getId()))));

        verify(roles, never()).save(any());
        verify(roles, never()).clearDefaultRoles();
    }

    @Test
    void cannotAddPermissionsByUpdatingOwnRole() {
        Set<Long> ids = permissionIds(operatorRole);
        ids.add(reviewCompany.getId());

        assertDenied(() -> service.updateRole(operatorRole.getId(), updateRequest("Role operator", ids)));

        assertFalse(operatorRole.getPermissions().contains(reviewCompany));
        verify(roles, never()).save(any());
    }

    @Test
    void cannotAddPermissionsThroughAssignPermissionEndpoint() {
        assertDenied(() -> service.assignPermissions(operatorRole.getId(), Set.of(reviewCompany.getId())));

        assertFalse(operatorRole.getPermissions().contains(reviewCompany));
        verify(roles, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"update", "assign", "remove", "delete"})
    void ordinaryAdminCannotChangeSuperAdminRole(String operation) {
        assertDenied(() -> mutateRole(superRole, operation));

        assertEquals(Role.SUPER_ADMIN_NAME, superRole.getName());
        assertTrue(superRole.getPermissions().contains(reviewCompany));
        verify(roles, never()).save(any());
        verify(roles, never()).delete(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"update", "assign", "remove", "delete"})
    void ordinaryAdminCannotModifyRoleOutsideOwnPermissionScope(String operation) {
        assertDenied(() -> mutateRole(higherRole, operation));

        assertEquals(Set.of(reviewCompany), higherRole.getPermissions());
        verify(roles, never()).save(any());
        verify(roles, never()).delete(any());
    }

    @Test
    void ordinaryAdminCannotRemoveSuperAdminRoleFromUser() {
        recipient.getRoles().add(superRole);

        assertDenied(() -> service.removeRoleFromUser(recipient.getId(), superRole.getId()));

        assertTrue(recipient.getRoles().contains(superRole));
        verify(users, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Super Admin", "super admin", " SUPER ADMIN "})
    void cannotCreateReservedSystemRoleName(String name) {
        assertThrows(BadRequestException.class, () -> service.createRole(createRequest(name, Set.of())));

        verify(roles, never()).save(any());
    }

    @Test
    void cannotRenameOrdinaryRoleToSuperAdminEvenWithEmptyPermissions() {
        assertThrows(BadRequestException.class, () -> service.updateRole(safeRole.getId(),
                updateRequest(" super admin ", Set.of())));

        assertEquals("Company reader", safeRole.getName());
    }

    @Test
    void superAdminCannotRenameDeleteOrMakeSystemRoleDefault() {
        makeActorSuperAdmin();
        assertThrows(BadRequestException.class, () -> service.updateRole(superRole.getId(),
                updateRequest("Ordinary role", permissionIds(superRole))));
        UpdateRoleRequest request = updateRequest(Role.SUPER_ADMIN_NAME, permissionIds(superRole));
        request.setDefaultRole(true);
        assertThrows(BadRequestException.class, () -> service.updateRole(superRole.getId(), request));
        assertThrows(BadRequestException.class, () -> service.deleteRole(superRole.getId()));

        verify(roles, never()).save(any());
        verify(roles, never()).delete(any());
        verify(roles, never()).clearDefaultRoles();
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"EMPLOYER", "JOB_SEEKER"})
    void rolesCanOnlyBeGrantedToAdminAccounts(UserRole userRole) {
        makeActorSuperAdmin();
        recipient.setRole(userRole);

        assertThrows(BadRequestException.class, () -> service.assignRolesToUser(recipient.getId(), Set.of(safeRole.getId())));

        assertTrue(recipient.getRoles().isEmpty());
        verify(users, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"EMPLOYER", "JOB_SEEKER"})
    void nonAdminActorCannotUseRoleManagementEvenWithRoleData(UserRole userRole) {
        makeActorSuperAdmin();
        actor.setRole(userRole);
        List<Executable> actions = List.of(
                () -> service.getAllRoles(),
                () -> service.getRoleById(safeRole.getId()),
                () -> service.createRole(createRequest("New role", Set.of())),
                () -> service.updateRole(safeRole.getId(), updateRequest("Reader", Set.of())),
                () -> service.deleteRole(safeRole.getId()),
                () -> service.assignPermissions(safeRole.getId(), Set.of(readCompany.getId())),
                () -> service.removePermissions(safeRole.getId(), Set.of(readCompany.getId())),
                () -> service.assignRolesToUser(recipient.getId(), Set.of(safeRole.getId())),
                () -> service.removeRoleFromUser(recipient.getId(), safeRole.getId()));

        actions.forEach(this::assertDenied);
        verify(roles, never()).save(any());
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void ordinaryAdminCanAssignAndRemoveRoleWithinOwnPermissions() {
        service.assignRolesToUser(recipient.getId(), Set.of(safeRole.getId()));
        assertEquals(Set.of(safeRole), recipient.getRoles());

        service.removeRoleFromUser(recipient.getId(), safeRole.getId());
        assertTrue(recipient.getRoles().isEmpty());
        verify(users, times(2)).saveAndFlush(recipient);
    }

    @Test
    void ordinaryAdminCanManageRolesWithinOwnPermissionScope() {
        assertEquals("New reader", service.createRole(createRequest(" New reader ", Set.of(readCompany.getId()))).getName());
        assertEquals("Reader renamed", service.updateRole(safeRole.getId(),
                updateRequest("Reader renamed", Set.of(readCompany.getId()))).getName());
        service.assignPermissions(safeRole.getId(), Set.of(readCompany.getId()));
        service.removePermissions(safeRole.getId(), Set.of(readCompany.getId()));
        assertTrue(safeRole.getPermissions().isEmpty());
        service.deleteRole(safeRole.getId());
        verify(roles).delete(safeRole);
    }

    @Test
    void superAdminCanGrantSuperAdminRoleToAnotherAdmin() {
        makeActorSuperAdmin();

        service.assignRolesToUser(recipient.getId(), Set.of(superRole.getId()));

        assertTrue(recipient.getRoles().contains(superRole));
        verify(users).saveAndFlush(recipient);
    }

    @Test
    void superAdminCanManageOrdinaryRolesAndSystemRolePermissions() {
        makeActorSuperAdmin();
        assertEquals("New reviewer", service.createRole(createRequest("New reviewer", Set.of(reviewCompany.getId()))).getName());
        service.assignPermissions(safeRole.getId(), Set.of(reviewCompany.getId()));
        assertTrue(safeRole.getPermissions().contains(reviewCompany));
        service.updateRole(superRole.getId(), updateRequest(Role.SUPER_ADMIN_NAME, permissionIds(superRole)));
        verify(roles).save(superRole);
    }

    @Test
    void mixedValidAndUnknownRoleIdsFailWithoutPartialAssignment() {
        assertThrows(ResourceNotFoundException.class, () -> service.assignRolesToUser(recipient.getId(), Set.of(safeRole.getId(), 999L)));
        assertTrue(recipient.getRoles().isEmpty());
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void allUnknownRoleIdsFailWithoutReportingSuccess() {
        assertThrows(ResourceNotFoundException.class, () -> service.assignRolesToUser(recipient.getId(), Set.of(999L)));
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void nullEmptyAndInvalidRoleIdsAreRejected() {
        for (Set<Long> ids : List.of(Set.<Long>of(), Set.of(0L), Set.of(-1L), new HashSet<>(java.util.Arrays.asList(20L, null)))) {
            assertThrows(BadRequestException.class, () -> service.assignRolesToUser(recipient.getId(), ids));
        }
        assertThrows(BadRequestException.class, () -> service.assignRolesToUser(recipient.getId(), null));
        assertTrue(recipient.getRoles().isEmpty());
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void roleNameAloneCannotBypassPermissionScope() {
        operatorRole.setName(Role.SUPER_ADMIN_NAME);
        assertDenied(() -> service.assignRolesToUser(actor.getId(), Set.of(higherRole.getId())));
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void systemCodeStillIdentifiesSuperAdminWhenItsDisplayLabelDiffers() {
        makeActorSuperAdmin();
        superRole.setName("Root operations");
        service.assignRolesToUser(recipient.getId(), Set.of(higherRole.getId()));
        assertTrue(recipient.getRoles().contains(higherRole));
    }

    @Test
    void lastAvailableSuperAdminCannotRemoveOwnSystemRole() {
        makeActorSuperAdmin();
        assertThrows(ConflictException.class, () -> service.removeRoleFromUser(actor.getId(), superRole.getId()));
        assertTrue(actor.getRoles().contains(superRole));
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void superAdminCanRemoveOwnRoleWhenAnotherAvailableSuperAdminExists() {
        makeActorSuperAdmin();
        when(users.countAvailableAdminsByRoleId(1L, actor.getId())).thenReturn(1L);
        service.removeRoleFromUser(actor.getId(), superRole.getId());
        assertTrue(actor.getRoles().isEmpty());
        verify(users).saveAndFlush(actor);
    }

    @ParameterizedTest
    @ValueSource(strings = {"internal_user_read", "internal_user_status_update"})
    void superAdminCannotRemoveARecoveryPermission(String name) {
        makeActorSuperAdmin();
        Permission permission = storedPermissions.values().stream().filter(p -> p.getName().equals(name)).findFirst().orElseThrow();
        assertThrows(ConflictException.class, () -> service.removePermissions(superRole.getId(), Set.of(permission.getId())));
        assertTrue(superRole.getPermissions().contains(permission));
        verify(roles, never()).save(any());
    }

    @Test
    void replacingSuperAdminPermissionsCannotRemoveRecoveryAccess() {
        makeActorSuperAdmin();
        assertThrows(ConflictException.class, () -> service.updateRole(superRole.getId(), updateRequest(superRole.getName(), Set.of(readCompany.getId()))));
        assertEquals(storedPermissions.size(), superRole.getPermissions().size());
        verify(roles, never()).save(any());
    }

    @Test
    void superAdminCanRemoveNonRecoveryPermission() {
        makeActorSuperAdmin();
        service.removePermissions(superRole.getId(), Set.of(reviewCompany.getId()));
        assertFalse(superRole.getPermissions().contains(reviewCompany));
    }

    @Test
    void rolePermissionRevokedWhileWaitingIsCheckedAgainBeforeMutation() {
        doAnswer(invocation -> { actor.getRoles().clear(); return null; }).when(mutationLock).acquire();
        assertDenied(() -> service.assignRolesToUser(recipient.getId(), Set.of(safeRole.getId())));
        assertTrue(recipient.getRoles().isEmpty());
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void ordinaryAdminCannotModifyAnAccountWithHigherRolesViaSafeRoleAssignment() {
        recipient.getRoles().add(higherRole);
        assertDenied(() -> service.assignRolesToUser(recipient.getId(), Set.of(safeRole.getId())));
        assertDenied(() -> service.removeRoleFromUser(recipient.getId(), safeRole.getId()));
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void oldFormCannotOverwriteRoleChangedSinceItWasRead() {
        var request=updateRequest("Reader renamed",Set.of(readCompany.getId()));
        safeRole.setDescription("Another Admin changed the description");
        assertThrows(ConflictException.class,()->service.updateRole(safeRole.getId(),request));
        assertEquals("Company reader",safeRole.getName());
        assertEquals("Another Admin changed the description",safeRole.getDescription());
        verify(roles,never()).save(any());
    }

    @Test
    void roleUpdateCannotOmitReadToken() {
        var request=updateRequest("Reader renamed",Set.of(readCompany.getId()));request.setExpectedVersion(null);
        assertThrows(BadRequestException.class,()->service.updateRole(safeRole.getId(),request));
        verify(roles,never()).save(any());
    }

    private void mutateRole(Role role, String operation) {
        switch (operation) {
            case "update" -> service.updateRole(role.getId(), updateRequest(role.getName(), Set.of(readCompany.getId())));
            case "assign" -> service.assignPermissions(role.getId(), Set.of(readCompany.getId()));
            case "remove" -> service.removePermissions(role.getId(), Set.of(reviewCompany.getId()));
            case "delete" -> service.deleteRole(role.getId());
            default -> throw new IllegalArgumentException(operation);
        }
    }

    private Permission permission(String name) {
        Permission existing = storedPermissions.values().stream().filter(p -> p.getName().equals(name)).findFirst().orElse(null);
        if (existing != null) return existing;
        Permission permission = Permission.builder().id((long) storedPermissions.size() + 1).name(name).build();
        storedPermissions.put(permission.getId(), permission);
        return permission;
    }

    private Role role(Long id, String name, Set<Permission> rolePermissions) {
        return role(id, name, rolePermissions, null);
    }

    private Role role(Long id, String name, Set<Permission> rolePermissions, SystemRoleCode code) {
        Role role = Role.builder().id(id).name(name).permissions(new HashSet<>(rolePermissions)).build();
        storedRoles.put(id, role);
        return role;
    }

    private User admin(Long id, Set<Role> userRoles) {
        return User.builder().id(id).role(UserRole.ADMIN).active(true).emailVerified(true)
                .roles(new HashSet<>(userRoles)).build();
    }

    private void makeActorSuperAdmin() {
        actor.setRoles(new HashSet<>(Set.of(superRole)));
    }

    private Set<Long> permissionIds(Role role) {
        return role.getPermissions().stream().map(Permission::getId).collect(Collectors.toSet());
    }

    private CreateRoleRequest createRequest(String name, Set<Long> permissionIds) {
        CreateRoleRequest request = new CreateRoleRequest();
        request.setName(name);
        request.setPermissionIds(permissionIds);
        return request;
    }

    private UpdateRoleRequest updateRequest(String name, Set<Long> permissionIds) {
        UpdateRoleRequest request = new UpdateRoleRequest();
        request.setName(name);
        request.setPermissionIds(permissionIds);
        var target = storedRoles.values().stream().filter(r -> r.getName().equalsIgnoreCase(name.trim()))
                .findFirst().orElse(safeRole);
        request.setExpectedVersion(AdminRoleReadToken.of(target));
        return request;
    }

    private void assertDenied(Executable action) {
        assertThrows(ForbiddenException.class, action);
    }
}
