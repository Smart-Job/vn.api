package org.backend.resume.service;

import org.backend.common.exception.BadRequestException;
import org.backend.file.dto.response.FileResponse;
import org.backend.file.entity.CommonFile;
import org.backend.file.enums.FileType;
import org.backend.file.repository.CommonFileRepository;
import org.backend.file.service.CommonFileService;
import org.backend.resume.dto.ResumeChildrenDto;
import org.backend.resume.dto.*;
import org.backend.resume.dto.request.UpdateResumeRequest;
import org.backend.resume.dto.request.ResumeFilterRequest;
import org.backend.resume.entity.Resume;
import org.backend.resume.entity.ResumeTemplate;
import org.backend.resume.entity.ResumeTemplateRevision;
import org.backend.resume.enums.ResumeSource;
import org.backend.resume.repository.*;
import org.backend.resume.service.impl.ResumeServiceImpl;
import org.backend.resume.service.parse.ResumeDraft;
import org.backend.user.entity.User;
import org.backend.user.repository.UserRepository;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ResumeServiceTest {
    private final ResumeRepository resumes = mock(ResumeRepository.class);
    private final ResumeTemplateRevisionRepository revisions = mock(ResumeTemplateRevisionRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserService users = mock(UserService.class);
    private final ResumeChildStore children = mock(ResumeChildStore.class);
    private final ResumeTemplateRepository templates = mock(ResumeTemplateRepository.class);
    private final CommonFileRepository fileRepository = mock(CommonFileRepository.class);
    private final CommonFileService files = mock(CommonFileService.class);
    private final ResumeService service = new ResumeServiceImpl(resumes, templates,
            revisions, fileRepository, userRepository, users, children, files);
    private final User user = User.builder().id(7L).build();

    @Test
    void searchUsesCurrentUserAndRequestFilters() {
        Resume resume = Resume.builder().id(9L).title("CV Backend")
                .resumeSource(ResumeSource.UPLOADED).sourceFileId(55L).avatarFileId(80L).build();
        ResumeFilterRequest filter = new ResumeFilterRequest();
        filter.setKeyword(" Backend ");
        filter.setPrimary(true);
        filter.setResumeSource(ResumeSource.UPLOADED);
        filter.setCreatedFrom(Instant.parse("2026-11-01T00:00:00Z"));
        filter.setCreatedTo(Instant.parse("2026-11-08T00:00:00Z"));
        filter.setPage(1);
        filter.setSize(2);
        when(users.getCurrentUserLogin()).thenReturn(user);
        when(resumes.searchOwned(eq(7L), eq("backend"), eq(true), isNull(), eq(ResumeSource.UPLOADED),
                eq(filter.getCreatedFrom()), eq(filter.getCreatedTo()), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(resume), PageRequest.of(1, 2), 3));

        var result = service.search(filter);

        assertEquals(3, result.getTotalItems());
        assertEquals(1, result.getPage());
        assertEquals("CV Backend", result.getItems().getFirst().getTitle());
        assertEquals(ResumeSource.UPLOADED, result.getItems().getFirst().getResumeSource());
        assertNull(result.getItems().getFirst().getTemplateCode());
        assertEquals(80L, result.getItems().getFirst().getAvatarFileId());
    }

    @Test
    void searchRejectsReversedCreationRange() {
        ResumeFilterRequest filter = new ResumeFilterRequest();
        filter.setCreatedFrom(Instant.parse("2026-11-08T00:00:00Z"));
        filter.setCreatedTo(Instant.parse("2026-11-01T00:00:00Z"));
        assertThrows(BadRequestException.class, () -> service.search(filter));
        verifyNoInteractions(resumes);
    }

    @Test
    void updateOverwritesResumeInPlace() {
        ResumeTemplate template = ResumeTemplate.builder().code("basic").active(true).build();
        ResumeTemplateRevision revision = ResumeTemplateRevision.builder().id(3L).template(template).build();
        Resume resume = Resume.builder().id(9L).user(user).templateRevision(revision)
                .resumeSource(ResumeSource.BUILDER).build();
        when(users.getCurrentUserLogin()).thenReturn(user);
        when(resumes.findOwnedForUpdate(9L, 7L)).thenReturn(Optional.of(resume));
        when(revisions.findById(3L)).thenReturn(Optional.of(revision));
        when(children.loadAll(9L)).thenReturn(emptyChildren());
        when(fileRepository.findById(80L)).thenReturn(Optional.of(
                CommonFile.builder().id(80L).type(FileType.RESUME_AVATAR).ownerUserId(7L).build()));

        String html = "<main><h1>CV tùy chỉnh</h1></main>";
        String summary = "  <p onclick=\"edit()\">Tóm tắt</p>\n";
        UpdateResumeRequest request = new UpdateResumeRequest(3L, html,
                new ResumeProfileDto("A", null, 80L, null, null, null, null, null, null, summary),
                null, null, null, List.of(new ResumeSkillDto(null, "Java")),
                null, null, null, List.of(new ResumeSectionGroupDto("ACTIVITY", List.of(
                        new ResumeSectionItemDto(null, "Tình nguyện", null, null, null, null, null)))));

        var response = service.update(9L, request);

        assertEquals(html, resume.getHtml());
        assertEquals(summary, resume.getSummary());
        assertNotNull(resume.getLastModifiedAt());
        assertEquals(html, response.getVersion().getHtml());
        assertEquals(ResumeSource.BUILDER, response.getResumeSource());
        assertEquals(80L, response.getAvatarFileId());
        assertEquals(80L, response.getVersion().getProfile().getAvatarFileId());
        verify(children).saveAll(eq(9L), argThat(data ->
                data.getSkills().size() == 1 && "Java".equals(data.getSkills().getFirst().getName())
                        && "ACTIVITY".equals(data.getSectionItems().getFirst().getSectionCode())));
        verify(resumes, never()).save(any());
    }

    @Test
    void uploadedResumeCannotBeEdited() {
        Resume resume = Resume.builder().id(9L).user(user).resumeSource(ResumeSource.UPLOADED)
                .sourceFileId(55L).build();
        when(users.getCurrentUserLogin()).thenReturn(user);
        when(resumes.findOwnedForUpdate(9L, 7L)).thenReturn(Optional.of(resume));

        BadRequestException error = assertThrows(BadRequestException.class,
                () -> service.update(9L, new UpdateResumeRequest()));

        assertEquals(org.backend.common.exception.ErrorMessage.RESUME_UPLOADED_READ_ONLY,
                error.getErrorMessage());
        verifyNoInteractions(revisions, children);
    }

    @Test
    void updateRejectsAnExperienceWithoutPosition() {
        ResumeTemplate template = ResumeTemplate.builder().code("basic").active(true).build();
        ResumeTemplateRevision revision = ResumeTemplateRevision.builder().id(3L).template(template).build();
        Resume resume = Resume.builder().id(9L).user(user).templateRevision(revision).build();
        when(users.getCurrentUserLogin()).thenReturn(user);
        when(resumes.findOwnedForUpdate(9L, 7L)).thenReturn(Optional.of(resume));
        when(revisions.findById(3L)).thenReturn(Optional.of(revision));
        UpdateResumeRequest request = new UpdateResumeRequest(3L, "<main></main>",
                new ResumeProfileDto("A", null, null, null, null, null, null, null, null, null), null,
                List.of(new ResumeExperienceDto(null, "Techmely Team", " ", "2024-12", null, true, null)),
                null, null, null, null, null, null);

        assertThrows(BadRequestException.class, () -> service.update(9L, request));
        verify(children, never()).saveAll(any(), any(ResumeChildrenDto.class));
    }

    @Test
    void createFromDraftSavesContentWithoutHtmlAndKeepsTheSourceFile() {
        User owner = User.builder().id(7L).fullName("Bui Duy Tung").email("tung@example.com").build();
        MockMultipartFile upload = new MockMultipartFile("file", "cv.pdf", "application/pdf", "%PDF".getBytes());
        CommonFile stored = CommonFile.builder().id(55L).fileName("cv.pdf").build();
        ResumeDraft draft = ResumeDraft.builder()
                .profile(new ResumeProfileDto(null, "Java Back-End Developer", null, null, "0362605011",
                        "2004-02-11", null, "Hà Nội", null, null))
                .experiences(List.of(new ResumeExperienceDto(null, "Techmely Team", null, "2024-12-11", null, true, null)))
                .build();
        when(users.getCurrentUserLogin()).thenReturn(owner);
        when(userRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(owner));
        when(files.uploadFile(upload, "resume-source")).thenReturn(stored);
        when(resumes.save(any(Resume.class))).thenAnswer(invocation -> {
            Resume saved = invocation.getArgument(0);
            saved.setId(12L);
            return saved;
        });
        when(children.loadAll(12L)).thenReturn(emptyChildren());
        when(fileRepository.findById(55L)).thenReturn(Optional.of(stored));
        when(files.toFileResponse(stored)).thenReturn(FileResponse.builder().id(55L).fileName("cv.pdf").build());

        var response = service.createFromDraft("BUI-DUY-TUNG-TopCV", draft, upload);

        verify(resumes).save(argThat(resume -> resume.getHtml() == null && resume.getSourceFileId() == 55L
                && resume.getResumeSource() == ResumeSource.UPLOADED
                && "Bui Duy Tung".equals(resume.getFullName()) && "tung@example.com".equals(resume.getEmail())
                && "0362605011".equals(resume.getPhone()) && "2004-02-11".equals(String.valueOf(resume.getDateOfBirth()))
                && "BUI-DUY-TUNG-TopCV".equals(resume.getTitle()) && resume.isPrimary()));
        verify(children).saveAll(eq(12L), any(ResumeChildrenDto.class));
        verify(resumes).save(argThat(resume -> resume.getTemplateRevision() == null));
        verifyNoInteractions(templates, revisions);
        assertEquals(55L, response.getSourceFile().getId());
        assertEquals(ResumeSource.UPLOADED, response.getResumeSource());
        assertNull(response.getVersion().getHtml());
        assertNull(response.getVersion().getTemplateHtml());
        assertNull(response.getVersion().getTemplateRevisionId());
        assertTrue(response.getVersion().getSectionDefinitions().isEmpty());
    }

    @Test
    void createFromDraftWorksWithoutAnActiveTemplate() {
        User owner = User.builder().id(7L).fullName("Candidate").build();
        ResumeDraft draft = ResumeDraft.builder().profile(new ResumeProfileDto(
                "Candidate", null, null, null, null, null, null, null, null, null)).build();
        MockMultipartFile upload = new MockMultipartFile("file", "cv.pdf", "application/pdf", "%PDF".getBytes());
        when(users.getCurrentUserLogin()).thenReturn(owner);
        when(userRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(owner));
        when(files.uploadFile(upload, "resume-source")).thenReturn(CommonFile.builder().id(55L).build());
        when(resumes.save(any(Resume.class))).thenAnswer(invocation -> {
            Resume saved = invocation.getArgument(0);
            saved.setId(12L);
            return saved;
        });
        when(children.loadAll(12L)).thenReturn(emptyChildren());

        var response = service.createFromDraft("Imported CV", draft, upload);

        assertNull(response.getVersion().getTemplateRevisionId());
        verify(resumes).save(argThat(resume -> resume.getTemplateRevision() == null));
        verifyNoInteractions(templates, revisions);
    }

    @Test
    void createFromDescriptionUsesChosenTemplateWithoutSourceFile() {
        User owner = User.builder().id(7L).fullName("Bui Duy Tung").email("tung@example.com").build();
        ResumeTemplate template = ResumeTemplate.builder().code("modern").active(true).build();
        ResumeTemplateRevision revision = ResumeTemplateRevision.builder().id(3L).template(template).build();
        ResumeDraft draft = ResumeDraft.builder()
                .profile(new ResumeProfileDto(null, "Tester", null, null, null, null, null, null, null, null))
                .build();
        when(users.getCurrentUserLogin()).thenReturn(owner);
        when(userRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(owner));
        when(revisions.findById(3L)).thenReturn(Optional.of(revision));
        when(resumes.save(any(Resume.class))).thenAnswer(invocation -> {
            Resume saved = invocation.getArgument(0);
            saved.setId(12L);
            return saved;
        });
        when(children.loadAll(12L)).thenReturn(emptyChildren());

        var response = service.createFromDescription("CV Tester", draft, 3L);

        verify(resumes).save(argThat(resume -> resume.getSourceFileId() == null
                && resume.getResumeSource() == ResumeSource.BUILDER && resume.getTemplateRevision() == revision
                && "Bui Duy Tung".equals(resume.getFullName()) && "CV Tester".equals(resume.getTitle())));
        verify(children).saveAll(eq(12L), any(ResumeChildrenDto.class));
        assertEquals(ResumeSource.BUILDER, response.getResumeSource());
    }

    @Test
    void duplicateCopiesHtmlAndStructuredRowsTogether() {
        String html = "<div class='cv-page' data-cv-format='1'><section data-section-code='PERSONAL'>A</section></div>";
        ResumeTemplateRevision revision = ResumeTemplateRevision.builder().id(3L).build();
        Resume source = Resume.builder().id(9L).user(user).title("CV A")
                .templateRevision(revision).html(html).fullName("A").avatarFileId(80L)
                .resumeSource(ResumeSource.BUILDER).build();
        ResumeChildrenDto data = new ResumeChildrenDto(
                List.of(new ResumeLinkDto(1L, "Portfolio", "https://example.com")),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
        when(users.getCurrentUserLogin()).thenReturn(user);
        when(userRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(user));
        when(resumes.findByIdAndUser_Id(9L, 7L)).thenReturn(Optional.of(source));
        when(resumes.save(any(Resume.class))).thenAnswer(invocation -> {
            Resume target = invocation.getArgument(0);
            target.setId(10L);
            return target;
        });
        when(children.loadAll(9L)).thenReturn(data);
        when(children.loadAll(10L)).thenReturn(data);

        var response = service.duplicate(9L, null);

        assertEquals(html, response.getVersion().getHtml());
        assertEquals(ResumeSource.BUILDER, response.getResumeSource());
        assertNull(response.getSourceFile());
        assertEquals(80L, response.getAvatarFileId());
        assertEquals("Portfolio", response.getVersion().getLinks().getFirst().getLabel());
        verify(children).saveAll(eq(10L), argThat(copy -> copy != data
                && copy.getLinks().getFirst().getId() == null
                && "Portfolio".equals(copy.getLinks().getFirst().getLabel())));
    }

    @Test
    void uploadedResumeCannotBeDuplicatedIntoAnEditableBuilder() {
        Resume source = Resume.builder().id(9L).user(user).resumeSource(ResumeSource.UPLOADED)
                .sourceFileId(55L).build();
        when(users.getCurrentUserLogin()).thenReturn(user);
        when(userRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(user));
        when(resumes.findByIdAndUser_Id(9L, 7L)).thenReturn(Optional.of(source));

        BadRequestException error = assertThrows(BadRequestException.class,
                () -> service.duplicate(9L, null));

        assertEquals(org.backend.common.exception.ErrorMessage.RESUME_UPLOADED_READ_ONLY,
                error.getErrorMessage());
        verify(resumes, never()).save(any());
    }

    @Test
    void snapshotKeepsContentAfterResumeIsEditedAgain() {
        String html = "<div class='cv-page' data-cv-format='1'><section data-section-code='SKILL'></section></div>";
        Resume resume = Resume.builder().id(9L).html(html).fullName("A")
                .templateRevision(ResumeTemplateRevision.builder().id(3L).build()).build();
        when(children.loadAll(9L)).thenReturn(new ResumeChildrenDto(
                List.of(), List.of(), List.of(), List.of(new ResumeSkillDto(1L, "Java")),
                List.of(), List.of(), List.of(), List.of()));

        String snapshot = service.snapshot(resume);
        resume.setHtml("<div>changed</div>");
        var content = service.renderSnapshot(snapshot);

        assertEquals(html, content.getHtml());
        assertEquals("A", content.getProfile().getFullName());
        assertEquals("Java", content.getSkills().getFirst().getName());
        assertEquals("SKILL", content.getSectionDefinitions().getFirst().getCode());
        assertNull(content.getTemplateHtml());
        verifyNoInteractions(revisions);
    }

    @Test
    void snapshotKeepsUploadedSourceFileAfterResumeChanges() {
        Resume resume = Resume.builder().id(9L).html("<div>Original</div>")
                .resumeSource(ResumeSource.UPLOADED).sourceFileId(55L)
                .templateRevision(ResumeTemplateRevision.builder().id(3L).build()).build();
        CommonFile source = CommonFile.builder().id(55L).type(FileType.RESUME_SOURCE)
                .ownerUserId(7L).fileName("original.pdf").build();
        when(children.loadAll(9L)).thenReturn(emptyChildren());
        when(fileRepository.findById(55L)).thenReturn(Optional.of(source));
        when(files.toFileResponse(source)).thenReturn(FileResponse.from(source, "/api/v1/files/55/download"));

        String snapshot = service.snapshot(resume);
        resume.setSourceFileId(99L);
        resume.setResumeSource(ResumeSource.BUILDER);

        var content = service.renderSnapshot(snapshot);
        assertEquals(ResumeSource.UPLOADED, content.getResumeSource());
        assertEquals(55L, content.getSourceFile().getId());
        assertNull(content.getHtml());
        assertNull(content.getTemplateHtml());
        assertNull(content.getTemplateRevisionId());
        assertTrue(content.getSectionDefinitions().isEmpty());
        assertEquals(source, service.sourceFile(snapshot));
        verifyNoInteractions(revisions);
    }

    @Test
    void snapshotOfUnsavedResumeRendersTemplateAndFrozenProfile() {
        ResumeTemplateRevision revision = ResumeTemplateRevision.builder().id(3L)
                .templateHtml("<div class='cv-page'>Template</div>").build();
        Resume resume = Resume.builder().id(9L).templateRevision(revision)
                .fullName("Original Name").build();
        when(children.loadAll(9L)).thenReturn(emptyChildren());
        when(revisions.findById(3L)).thenReturn(Optional.of(revision));

        String snapshot = service.snapshot(resume);
        resume.setFullName("Edited Later");
        var content = service.renderSnapshot(snapshot);

        assertNull(content.getHtml());
        assertEquals(revision.getTemplateHtml(), content.getTemplateHtml());
        assertEquals("Original Name", content.getProfile().getFullName());
    }

    @Test
    void readsSnapshotsWrittenByMigrationAndIgnoresUnknownFields() {
        String snapshot = """
                {"schemaVersion": 1, "versionNo": 3, "templateRevisionId": 3, "html": "<div></div>",
                 "profile": {"fullName": "A", "dateOfBirth": "2000-01-31", "avatarFileId": null},
                 "experiences": [{"id": 5, "companyName": "B", "position": "Dev", "startDate": "2024-05",
                                  "endDate": null, "current": true, "description": null}],
                 "educations": [{"id": 6, "schoolName": "C", "gpa": 3.50, "gpaScale": 4.00, "startDate": "2019",
                                 "current": false}],
                 "sectionItems": [{"sectionCode": "ACTIVITY", "items": [{"id": 7, "title": "D"}]}],
                 "addedLater": {"any": "value"}}
                """;

        var content = service.renderSnapshot(snapshot);

        assertEquals(3L, content.getTemplateRevisionId());
        assertEquals(ResumeSource.BUILDER, content.getResumeSource());
        assertNull(content.getSourceFile());
        assertEquals("2000-01-31", content.getProfile().getDateOfBirth());
        assertTrue(content.getExperiences().getFirst().getCurrent());
        assertEquals(0, new BigDecimal("3.5").compareTo(content.getEducations().getFirst().getGpa()));
        assertEquals("D", content.getSectionItems().getFirst().getItems().getFirst().getTitle());
    }

    private ResumeChildrenDto emptyChildren() {
        return new ResumeChildrenDto(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    }
}
