package org.backend.file.admin;

import org.backend.common.exception.GlobalExceptionHandler;
import org.backend.common.exception.UnauthorizedException;
import org.backend.common.i18n.ErrorMessageLanguage;
import org.backend.file.admin.repository.AdminFileReferenceRepository;
import org.backend.file.admin.service.AdminFileAccessPolicy;
import org.backend.file.config.FileStorageProperties;
import org.backend.file.controller.FileUploadController;
import org.backend.file.entity.CommonFile;
import org.backend.file.enums.FileType;
import org.backend.file.repository.CommonFileRepository;
import org.backend.file.service.FileUrlResolver;
import org.backend.file.service.impl.LocalCommonFileServiceImpl;
import org.backend.permission.entity.Permission;
import org.backend.role.entity.Role;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AdminFileAccessTest {

    private static final byte[] PAYLOAD = "private test document".getBytes(StandardCharsets.UTF_8);
    private final CommonFileRepository files = mock(CommonFileRepository.class);
    private final AdminFileReferenceRepository references = mock(AdminFileReferenceRepository.class);
    private final UserService users = mock(UserService.class);
    @TempDir
    Path storage;
    private CommonFile file;
    private User actor;
    private LocalCommonFileServiceImpl service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() throws Exception {
        actor = User.builder().id(100L).role(UserRole.ADMIN).active(true).emailVerified(true).build();
        file = CommonFile.builder().id(55L).ownerUserId(200L).type(FileType.DOCUMENT)
                .filePath("/api/v1/files/55/download").storagePath("private.bin")
                .fileName("document.pdf").storedFileName("private.bin")
                .contentType("application/pdf").sizeBytes((long) PAYLOAD.length).build();
        Files.write(storage.resolve(file.getStoragePath()), PAYLOAD);
        FileStorageProperties properties = new FileStorageProperties();
        properties.setRootDir(storage.toString());
        service = spy(new LocalCommonFileServiceImpl(files, properties, new FileUrlResolver(properties), users,
                new AdminFileAccessPolicy(references)));
        when(users.getCurrentUserLogin()).thenAnswer(invocation -> {
            if (actor == null) {
                throw new UnauthorizedException();
            }
            return actor;
        });
        when(files.findById(file.getId())).thenReturn(Optional.of(file));
        when(files.findFirstByFilePath(file.getFilePath())).thenReturn(Optional.of(file));
        when(files.findFirstByFileName(file.getFileName())).thenReturn(Optional.of(file));
        mvc = MockMvcBuilders.standaloneSetup(new FileUploadController(service))
                .setControllerAdvice(new GlobalExceptionHandler(mock(ErrorMessageLanguage.class))).build();
    }

    @ParameterizedTest
    @EnumSource(value = FileType.class, names = {"DOCUMENT", "BUSINESS_REGISTRATION", "RESUME_VIDEO", "FAQ"})
    void adminWithoutPermissionCannotReadForeignPrivateFileThroughAnyRoute(FileType type) throws Exception {
        file.setType(type);
        assertPrivateRoutesDenied();
        verify(service, never()).loadAsResource(any());
        verifyNoInteractions(references);
    }

    @Test
    void companyReaderCanReadDocumentAttachedToVerificationRequest() throws Exception {
        companyDocument();
        grant("company_verification_read");
        when(references.isCompanyVerificationDocument(file.getId(), file.getOwnerUserId())).thenReturn(true);

        assertPrivateRoutesAllowed();
    }

    @Test
    void companyReaderCannotReadUnsubmittedDocument() throws Exception {
        companyDocument();
        grant("company_verification_read");

        assertPrivateRoutesDenied();
    }

    @Test
    void companyReviewerWithoutReadPermissionCannotReadDocument() throws Exception {
        companyDocument();
        grant("company_verification_review");
        when(references.isCompanyVerificationDocument(file.getId(), file.getOwnerUserId())).thenReturn(true);

        assertPrivateRoutesDenied();
        verifyNoInteractions(references);
    }

    @Test
    void companyReaderCannotReadDocumentWithMismatchedOwner() throws Exception {
        companyDocument();
        grant("company_verification_read");
        when(references.isCompanyVerificationDocument(file.getId(), 201L)).thenReturn(true);

        assertPrivateRoutesDenied();
    }

    @Test
    void unrelatedUserReadPermissionDoesNotGrantDocumentAccess() throws Exception {
        companyDocument();
        grant("internal_user_read", "resume_admin_read");
        when(references.isCompanyVerificationDocument(file.getId(), file.getOwnerUserId())).thenReturn(true);

        assertPrivateRoutesDenied();
    }

    @Test
    void superAdminRoleNameDoesNotBypassPermissionAndReferenceChecks() throws Exception {
        companyDocument();
        actor.getRoles().add(Role.builder().name(Role.SUPER_ADMIN_NAME).build());

        assertPrivateRoutesDenied();
    }

    @ParameterizedTest
    @EnumSource(value = FileType.class, names = {"DOCUMENT", "BUSINESS_REGISTRATION", "RESUME_VIDEO", "FAQ"})
    void adminCanReadOwnUploadedPrivateFilesWithoutBusinessPermission(FileType type) throws Exception {
        file.setType(type);
        file.setOwnerUserId(actor.getId());

        assertPrivateRoutesAllowed();
        verifyNoInteractions(references);
    }

    @Test
    void documentAccessStopsWhenRequiredPermissionIsRemoved() throws Exception {
        companyDocument();
        grant("company_verification_read");
        when(references.isCompanyVerificationDocument(file.getId(), file.getOwnerUserId())).thenReturn(true);
        mvc.perform(get(file.getFilePath())).andExpect(status().isOk());

        actor.getRoles().clear();

        assertPrivateRoutesDenied();
    }

    @Test
    void documentAccessStopsWhenBusinessReferenceIsRemoved() throws Exception {
        companyDocument();
        grant("company_verification_read");
        when(references.isCompanyVerificationDocument(file.getId(), file.getOwnerUserId())).thenReturn(true);
        mvc.perform(get(file.getFilePath())).andExpect(status().isOk());

        when(references.isCompanyVerificationDocument(file.getId(), file.getOwnerUserId())).thenReturn(false);

        assertPrivateRoutesDenied();
    }

    @Test
    void privateFileWithoutOwnerIsDeniedEvenToAdminWithReadPermissions() throws Exception {
        companyDocument();
        file.setOwnerUserId(null);
        grant("company_verification_read", "resume_admin_read", "application_admin_read");

        assertPrivateRoutesDenied();
        verifyNoInteractions(references);
    }

    @Test
    void privateFileWithUnknownTypeIsDenied() throws Exception {
        file.setType(null);
        grant("company_verification_read", "resume_admin_read", "application_admin_read");

        assertPrivateRoutesDenied();
    }

    @ParameterizedTest
    @EnumSource(value = FileType.class, names = {"AVATAR", "IMAGE", "FAQ", "COMPANY_LOGO", "COMPANY_COVER", "POST_IMAGE", "PUSH_NOTIFICATION_IMAGE"})
    void publicImageDownloadsRemainAvailableWithoutLogin(FileType type) throws Exception {
        file.setType(type);
        file.setContentType("image/png");
        actor = null;

        mvc.perform(get(file.getFilePath())).andExpect(status().isOk()).andExpect(content().bytes(PAYLOAD));
        verifyNoInteractions(users, references);
    }

    @Test
    void resumeAvatarIsAvailableWithoutLogin() throws Exception {
        file.setType(FileType.RESUME_AVATAR);
        file.setContentType("image/png");
        actor = null;

        assertPrivateRoutesAllowed();
        mvc.perform(get("/api/v1/files/images/{name}", file.getFileName()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.filePath").isNotEmpty());
        verifyNoInteractions(users, references);
    }

    @Test
    void resumeSourceRequiresOwnerThroughGenericFileRoutes() throws Exception {
        file.setType(FileType.RESUME_SOURCE);
        actor = null;
        mvc.perform(get(file.getFilePath())).andExpect(status().isUnauthorized());

        actor = User.builder().id(300L).role(UserRole.EMPLOYER).build();
        assertPrivateRoutesDenied();

        actor = User.builder().id(file.getOwnerUserId()).role(UserRole.JOB_SEEKER).build();
        assertPrivateRoutesAllowed();
    }

    @Test
    void nonOwnerCannotReadOtherPrivateFiles() throws Exception {
        actor.setRole(UserRole.EMPLOYER);
        assertPrivateRoutesDenied();
    }

    @Test
    void anonymousPrivateDownloadStillRequiresAuthentication() throws Exception {
        actor = null;

        mvc.perform(get(file.getFilePath())).andExpect(status().isUnauthorized());
        verify(service, never()).loadAsResource(any());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"EMPLOYER", "JOB_SEEKER"})
    void nonAdminCanStillDownloadOwnPrivateFiles(UserRole role) throws Exception {
        actor.setRole(role);
        file.setOwnerUserId(actor.getId());

        assertPrivateRoutesAllowed();
        verifyNoInteractions(references);
    }

    @Test
    void inactiveOrUnverifiedAdminCannotReadPrivateFileEvenWhenOwner() {
        file.setOwnerUserId(actor.getId());
        actor.setActive(false);
        assertThrows(org.backend.common.exception.ResourceNotFoundException.class,
                () -> service.ensureDownloadAllowed(file));
        actor.setActive(true);
        actor.setEmailVerified(false);
        assertThrows(org.backend.common.exception.ResourceNotFoundException.class,
                () -> service.ensureDownloadAllowed(file));
    }

    private void companyDocument() {
        file.setType(FileType.BUSINESS_REGISTRATION);
    }

    private void grant(String... names) {
        Set<Permission> granted = Stream.of(names).map(name -> Permission.builder().name(name).build())
                .collect(Collectors.toSet());
        actor.setRoles(new HashSet<>(Set.of(Role.builder().name("Test Admin role").permissions(granted).build())));
    }

    private void assertPrivateRoutesDenied() throws Exception {
        mvc.perform(get("/api/v1/files/{id}", file.getId()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.success").value(false));
        mvc.perform(get(file.getFilePath())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/files/presigned").param("key", file.getFilePath()))
                .andExpect(status().isNotFound());
    }

    private void assertPrivateRoutesAllowed() throws Exception {
        mvc.perform(get("/api/v1/files/{id}", file.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(file.getId()));
        mvc.perform(get(file.getFilePath())).andExpect(status().isOk()).andExpect(content().bytes(PAYLOAD));
        mvc.perform(get("/api/v1/files/presigned").param("key", file.getFilePath()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.url").isNotEmpty());
    }
}
