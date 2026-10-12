package org.backend.resume.service;

import org.backend.file.repository.CommonFileRepository;
import org.backend.resume.dto.ResumeChildrenDto;
import org.backend.resume.dto.*;
import org.backend.resume.dto.request.UpdateResumeRequest;
import org.backend.resume.dto.request.ResumeFilterRequest;
import org.backend.resume.entity.Resume;
import org.backend.resume.entity.ResumeTemplate;
import org.backend.resume.entity.ResumeTemplateRevision;
import org.backend.resume.repository.*;
import org.backend.resume.service.impl.ResumeServiceImpl;
import org.backend.user.entity.User;
import org.backend.user.repository.UserRepository;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ResumeServiceTest {
    private final ResumeRepository resumes = mock(ResumeRepository.class);
    private final ResumeTemplateRevisionRepository revisions = mock(ResumeTemplateRevisionRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserService users = mock(UserService.class);
    private final ResumeChildStore children = mock(ResumeChildStore.class);
    private final ResumeService service = new ResumeServiceImpl(resumes, mock(ResumeTemplateRepository.class),
            revisions, mock(CommonFileRepository.class), userRepository, users, children);
    private final User user = User.builder().id(7L).build();

    @Test
    void searchUsesCurrentUserAndRequestFilters() {
        ResumeTemplate template = ResumeTemplate.builder().code("basic").build();
        ResumeTemplateRevision revision = ResumeTemplateRevision.builder().template(template).build();
        Resume resume = Resume.builder().id(9L).title("CV Backend").templateRevision(revision).build();
        ResumeFilterRequest filter = new ResumeFilterRequest();
        filter.setKeyword(" Backend ");
        filter.setPrimary(true);
        filter.setTemplateCode(" BASIC ");
        filter.setPage(1);
        filter.setSize(2);
        when(users.getCurrentUserLogin()).thenReturn(user);
        when(resumes.searchOwned(eq(7L), eq("backend"), eq(true), eq("basic"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(resume), PageRequest.of(1, 2), 3));

        var result = service.search(filter);

        assertEquals(3, result.getTotalItems());
        assertEquals(1, result.getPage());
        assertEquals("CV Backend", result.getItems().getFirst().getTitle());
    }

    @Test
    void updateOverwritesResumeInPlace() {
        ResumeTemplate template = ResumeTemplate.builder().code("basic").active(true).build();
        ResumeTemplateRevision revision = ResumeTemplateRevision.builder().id(3L).template(template).build();
        Resume resume = Resume.builder().id(9L).user(user).templateRevision(revision).build();
        when(users.getCurrentUserLogin()).thenReturn(user);
        when(resumes.findOwnedForUpdate(9L, 7L)).thenReturn(Optional.of(resume));
        when(revisions.findById(3L)).thenReturn(Optional.of(revision));
        when(children.loadAll(9L)).thenReturn(emptyChildren());

        String html = "<main><h1>CV tùy chỉnh</h1></main>";
        String summary = "  <p onclick=\"edit()\">Tóm tắt</p>\n";
        UpdateResumeRequest request = new UpdateResumeRequest(3L, html,
                new ResumeProfileDto("A", null, null, null, null, null, null, null, null, summary),
                null, null, null, List.of(new ResumeSkillDto(null, "Java")),
                null, null, null, List.of(new ResumeSectionGroupDto("ACTIVITY", List.of(
                        new ResumeSectionItemDto(null, "Tình nguyện", null, null, null, null, null)))));

        var response = service.update(9L, request);

        assertEquals(html, resume.getHtml());
        assertEquals(summary, resume.getSummary());
        assertNotNull(resume.getLastModifiedAt());
        assertEquals(html, response.getVersion().getHtml());
        InOrder order = inOrder(children);
        order.verify(children).deleteAll(9L);
        order.verify(children).saveAll(eq(9L), same(request));
        verify(resumes, never()).save(any());
    }

    @Test
    void duplicateCopiesHtmlAndStructuredRowsTogether() {
        String html = "<div class='cv-page' data-cv-format='1'><section data-section-code='PERSONAL'>A</section></div>";
        ResumeTemplateRevision revision = ResumeTemplateRevision.builder().id(3L).build();
        Resume source = Resume.builder().id(9L).user(user).title("CV A")
                .templateRevision(revision).html(html).fullName("A").build();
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
        assertEquals("Portfolio", response.getVersion().getLinks().getFirst().getLabel());
        verify(children).saveAll(10L, data);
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
        assertEquals("2000-01-31", content.getProfile().getDateOfBirth());
        assertTrue(content.getExperiences().getFirst().getCurrent());
        assertEquals(0, new BigDecimal("3.5").compareTo(content.getEducations().getFirst().getGpa()));
        assertEquals("D", content.getSectionItems().getFirst().getItems().getFirst().getTitle());
    }

    private ResumeChildrenDto emptyChildren() {
        return new ResumeChildrenDto(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    }
}
