package org.backend.user.admin;

import org.backend.auth.repository.RefreshTokenRepository;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ForbiddenException;
import org.backend.company.repository.CompanyRepository;
import org.backend.permission.entity.Permission;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.role.entity.Role;
import org.backend.role.service.AdminAccessPolicy;
import org.backend.role.service.AdminMutationLock;
import org.backend.user.admin.dto.request.AdminUpdateUserStatusRequest;
import org.backend.user.admin.service.impl.AdminUserManagementServiceImpl;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminUserSecurityTest {
    private final org.backend.role.repository.RoleRepository roleRepository = mock(org.backend.role.repository.RoleRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final UserService currentUser = mock(UserService.class);
    private final AdminMutationLock lock = mock(AdminMutationLock.class);
    private final RefreshTokenRepository tokens = mock(RefreshTokenRepository.class);
    private final CompanyRepository companies = mock(CompanyRepository.class);
    private final EmployerPostRepository posts = mock(EmployerPostRepository.class);
    private User actor;
    private User target;
    private Role superRole;
    private AdminUserManagementServiceImpl service;

    @BeforeEach
    void setUp() {
        superRole = Role.builder().id(7L).name("Root operations")
                .permissions(AdminAccessPolicy.RECOVERY_PERMISSIONS.stream().map(name -> Permission.builder().name(name).build()).collect(Collectors.toSet())).build();
        actor = user(1L, UserRole.ADMIN, Set.of(superRole));
        target = user(2L, UserRole.JOB_SEEKER, Set.of());
        when(roleRepository.findByIdWithPermissions(7L)).thenReturn(Optional.of(superRole));
        when(users.countAvailableAdminsByRoleId(7L, -1L)).thenReturn(1L);
        when(currentUser.getCurrentUserLogin()).thenAnswer(invocation -> actor);
        when(users.findWithRolesById(2L)).thenAnswer(invocation -> Optional.of(target));
        when(users.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(companies.findByOwnerId(anyLong())).thenReturn(Optional.empty());
        service = new AdminUserManagementServiceImpl(users, new AdminAccessPolicy(lock, currentUser, users, new org.backend.role.service.AdminRoleIdentity(roleRepository, users, "7")), mock(org.backend.audit.AdminAuditService.class), companies,
                tokens, posts,
                mock(org.backend.user.admin.service.AdminUserState.class));
    }

    @Test
    void accountPageLoadsCompanySummariesInOneBatchAndPreservesPaging() {
        var pageable=org.springframework.data.domain.PageRequest.of(0,20);
        when(users.findAll(any(org.springframework.data.jpa.domain.Specification.class),eq(pageable)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(java.util.List.of(target,actor),pageable,2));
        var company=mock(CompanyRepository.AdminOwnerSummary.class);
        when(company.getOwnerId()).thenReturn(2L);when(company.getCompanyId()).thenReturn(9L);
        when(company.getCompanyName()).thenReturn("Target company");
        when(companies.findAdminSummariesByOwnerIds(anyCollection())).thenReturn(java.util.List.of(company));
        var result=service.getUsers(null,null,null,null,pageable);
        assertEquals(2,result.getTotalItems());assertEquals(2L,result.getItems().getFirst().getId());
        assertEquals("Target company",result.getItems().getFirst().getCompanyName());
        assertNull(result.getItems().getLast().getCompanyId());
        verify(companies).findAdminSummariesByOwnerIds(java.util.List.of(2L,1L));
        verify(companies,never()).findByOwnerId(anyLong());
        verify(users).findAdminPageUsersWithRoles(java.util.List.of(2L,1L));
    }

    @Test
    void reversedCreatedRangeIsRejectedBeforeQueryingAccounts() {
        var start=java.time.Instant.parse("2026-10-25T00:00:00Z");
        assertThrows(BadRequestException.class,()->service.getUsers(null,null,null,null,start,start.minusSeconds(1),null,null,org.springframework.data.domain.PageRequest.of(0,20)));
        verify(users,never()).findAll(any(org.springframework.data.jpa.domain.Specification.class),any(org.springframework.data.domain.Pageable.class));
    }
    @Test
    void reversedLastLoginRangeIsRejectedBeforeQueryingAccounts() {
        var start=java.time.Instant.parse("2026-10-25T00:00:00Z");
        assertThrows(BadRequestException.class,()->service.getUsers(null,null,null,null,null,null,start,start.minusSeconds(1),org.springframework.data.domain.PageRequest.of(0,20)));
        verify(users,never()).findAll(any(org.springframework.data.jpa.domain.Specification.class),any(org.springframework.data.domain.Pageable.class));
    }
    @Test
    void oversizedSearchIsRejectedBeforeQueryingAccounts() {
        assertThrows(BadRequestException.class,()->service.getUsers("x".repeat(201),null,null,null,null,null,null,null,org.springframework.data.domain.PageRequest.of(0,20)));
        verify(users,never()).findAll(any(org.springframework.data.jpa.domain.Specification.class),any(org.springframework.data.domain.Pageable.class));
    }

    @Test
    void overviewDoesNotExposeRelatedDetailsWithoutTheirPermissions() {
        var result=service.getUserOverview(2L);
        assertEquals(2L,result.getUserId());
        assertNotNull(result.getGeneratedAt());
        assertTrue(result.getRelatedResources().isEmpty());
        assertNull(result.getEmployerPostCount());
        assertNull(result.getPostsByStatus());
        verifyNoInteractions(posts);
        verify(companies,never()).findByOwnerId(anyLong());
    }
    @Test void overviewOnlyReturnsPostStatisticsWhenPostReadPermissionIsGranted() {
        superRole.getPermissions().add(Permission.builder().name("post_admin_read").build());
        when(posts.countByEmployer_Id(2L)).thenReturn(3L);
        when(posts.countByStatusForEmployer(2L)).thenReturn(java.util.Collections.singletonList(new Object[]{org.backend.post.enums.PostStatus.ACTIVE,3L}));
        var result=service.getUserOverview(2L);
        assertEquals(2L,result.getUserId());
        assertEquals(3L,result.getEmployerPostCount());
        assertEquals(3L,result.getPostsByStatus().get(org.backend.post.enums.PostStatus.ACTIVE));
        assertEquals(Set.of("posts"),result.getRelatedResources().keySet());
        assertNull(result.getCompanyId());
    }
    @Test
    void overviewOfMissingAccountIsNotAnEmptyProfile() {
        assertThrows(org.backend.common.exception.ResourceNotFoundException.class,()->service.getUserOverview(999L));
    }

    private AdminUpdateUserStatusRequest status() {
        var r = new AdminUpdateUserStatusRequest(); r.setActive(false); r.setExpectedVersion(org.backend.user.admin.service.AdminUserReadToken.of(target));
        r.setReasonCode(org.backend.user.admin.dto.request.AccountActionReason.POLICY_VIOLATION); return r;
    }
    @Test void retiredProfilePermissionDoesNotAllowStatusChanges() {
        actor.setRoles(Set.of(Role.builder().permissions(Set.of(Permission.builder().name("internal_user_update").build())).build()));
        assertThrows(ForbiddenException.class,()->service.updateStatus(2L,status()));
    }
    @Test void staleVersionRejectsStatusChangeAfterConcurrentProfileEdit() {
        var staleStatus = status();
        target.setFullName("Concurrent profile edit");
        assertThrows(ConflictException.class,()->service.updateStatus(2L,staleStatus));
        verify(users,never()).saveAndFlush(any());
    }
    @Test void reasonRequiredAndBoundToOperation() {
        var r=status();r.setReasonCode(null);
        assertThrows(BadRequestException.class,()->service.updateStatus(2L,r));
        r.setReasonCode(org.backend.user.admin.dto.request.AccountActionReason.APPEAL_ACCEPTED);
        assertThrows(BadRequestException.class,()->service.updateStatus(2L,r));
    }
    @Test void disablingRevokesRefreshTokens() {
        service.updateStatus(2L,status());assertFalse(target.isActive());
        verify(tokens).revokeActiveTokensByUserId(eq(2L),any());
    }
    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"JOB_SEEKER", "EMPLOYER"})
    void ordinaryAccountStatusDoesNotRequireRecoveryRole(UserRole role) {
        target.setRole(role);
        when(roleRepository.findByIdWithPermissions(7L)).thenReturn(Optional.empty());
        service.updateStatus(2L, status());
        assertFalse(target.isActive());
        verify(tokens).revokeActiveTokensByUserId(eq(2L), any());
    }

    @Test void missingRecoverySettingAllowsOnlyOrdinaryAccounts() {
        var identity = new org.backend.role.service.AdminRoleIdentity(roleRepository, users, "");
        var policy = new AdminAccessPolicy(lock, currentUser, users, identity);
        actor.setRoles(Set.of(Role.builder().id(8L).permissions(Set.of(
                Permission.builder().name("internal_user_status_update").build())).build()));
        var ordinary = new AdminUserManagementServiceImpl(users, policy,
                mock(org.backend.audit.AdminAuditService.class), companies, tokens, posts,
                mock(org.backend.user.admin.service.AdminUserState.class));
        target.setActive(false);
        var unlock = status();
        unlock.setActive(true);
        unlock.setReasonCode(org.backend.user.admin.dto.request.AccountActionReason.ACCOUNT_RECOVERED);
        ordinary.updateStatus(2L, unlock);
        assertTrue(target.isActive());
        target.setRole(UserRole.ADMIN);
        assertThrows(ForbiddenException.class, () -> ordinary.updateStatus(2L, status()));
        verify(users, times(1)).saveAndFlush(any());
        verifyNoInteractions(tokens);
    }

    @Test void invalidRecoveryRoleStillBlocksAccountsWithRoleAssignments() {
        target.getRoles().add(superRole);
        when(roleRepository.findByIdWithPermissions(7L)).thenReturn(Optional.empty());
        assertThrows(ForbiddenException.class, () -> service.updateStatus(2L, status()));
        verify(users, never()).saveAndFlush(any());
        verifyNoInteractions(tokens);
    }

    @Test void invalidRecoveryRoleStillBlocksAdminStatusChanges() {
        target.setRole(UserRole.ADMIN);
        when(roleRepository.findByIdWithPermissions(7L)).thenReturn(Optional.empty());
        assertThrows(ForbiddenException.class, () -> service.updateStatus(2L, status()));
        verify(users, never()).saveAndFlush(any());
        verifyNoInteractions(tokens);
    }

    @Test void lastSuperAdminGuardStillApplies() {
        target.setRole(UserRole.ADMIN);target.getRoles().add(superRole);
        assertThrows(ConflictException.class,()->service.updateStatus(2L,status()));
    }
    @Test void selfLockRemainsForbidden() {
        target.setId(1L);when(users.findWithRolesById(1L)).thenReturn(Optional.of(target));
        assertThrows(BadRequestException.class,()->service.updateStatus(1L,status()));
    }
    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"JOB_SEEKER", "EMPLOYER"})
    void nonAdminCannotLockAccountEvenWithMatchingPermission(UserRole role) {
        actor.setRole(role);
        assertThrows(ForbiddenException.class, () -> service.updateStatus(2L, status()));
        verify(users, never()).saveAndFlush(any());
        verifyNoInteractions(tokens);
    }
    @Test void unlockingPreservesEmailAndActorWithoutRevokingRefreshTokens() {
        target.setActive(false);
        target.setEmailVerified(false);
        var request = status();
        request.setActive(true);
        request.setReasonCode(org.backend.user.admin.dto.request.AccountActionReason.ACCOUNT_RECOVERED);
        service.updateStatus(2L, request);
        assertTrue(target.isActive());
        assertFalse(target.isEmailVerified());
        assertEquals(UserRole.JOB_SEEKER, target.getRole());
        assertEquals("Original", target.getFullName());
        verifyNoInteractions(tokens);
    }
    @Test void actorLosingPermissionWhileWaitingCannotWrite() {
        doAnswer(i->{actor.getRoles().clear();return null;}).when(lock).acquire();
        assertThrows(ForbiddenException.class,()->service.updateStatus(2L,status()));
    }

    private User user(Long id, UserRole actor, Set<Role> roles) {
        return User.builder().id(id).email("test" + id + "@example.com").fullName("Original").role(actor)
                .active(true).emailVerified(true).roles(new HashSet<>(roles)).build();
    }
}
