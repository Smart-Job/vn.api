package org.backend.resume.service;

import org.backend.file.repository.CommonFileRepository;
import org.backend.common.exception.ConflictException;
import org.backend.resume.dto.ResumeChildrenDto;
import org.backend.resume.dto.*;
import org.backend.resume.dto.request.UpdateResumeRequest;
import org.backend.resume.dto.request.ResumeFilterRequest;
import org.backend.resume.dto.request.ResumeVersionFilterRequest;
import org.backend.resume.entity.Resume;
import org.backend.resume.entity.ResumeTemplate;
import org.backend.resume.entity.ResumeTemplateRevision;
import org.backend.resume.entity.ResumeVersion;
import org.backend.resume.repository.*;
import org.backend.resume.service.impl.ResumeServiceImpl;
import org.backend.user.entity.User;
import org.backend.user.repository.UserRepository;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ResumeServiceTest {
    @Test
    void updateRejectsStaleBaseVersionWithoutCreatingAnotherVersion() {
        ResumeRepository resumes = mock(ResumeRepository.class);
        ResumeVersionRepository versions = mock(ResumeVersionRepository.class);
        ResumeTemplateRevisionRepository revisions = mock(ResumeTemplateRevisionRepository.class);
        UserService users = mock(UserService.class);
        ResumeChildStore children = mock(ResumeChildStore.class);
        ResumeService service = new ResumeServiceImpl(resumes, versions, mock(ResumeTemplateRepository.class),
                revisions, mock(CommonFileRepository.class), mock(UserRepository.class), users, children);
        when(users.getCurrentUserLogin()).thenReturn(User.builder().id(7L).build());
        when(resumes.findOwnedForUpdate(9L, 7L)).thenReturn(Optional.of(Resume.builder()
                .currentVersion(ResumeVersion.builder().versionNo(2).build()).build()));
        UpdateResumeRequest request = new UpdateResumeRequest(1, 3L, "<div></div>",
                new ResumeProfileDto(), null, null, null, null, null, null, null, null);

        assertThrows(ConflictException.class, () -> service.update(9L, request));
        verifyNoInteractions(versions, revisions, children);
    }

    @Test
    void searchUsesCurrentUserAndRequestFilters() {
        ResumeRepository resumes = mock(ResumeRepository.class);
        UserService users = mock(UserService.class);
        ResumeService service = new ResumeServiceImpl(resumes, mock(ResumeVersionRepository.class),
                mock(ResumeTemplateRepository.class), mock(ResumeTemplateRevisionRepository.class),
                mock(CommonFileRepository.class), mock(UserRepository.class), users, mock(ResumeChildStore.class));
        User user = User.builder().id(7L).build();
        ResumeTemplate template = ResumeTemplate.builder().code("basic").build();
        ResumeTemplateRevision revision = ResumeTemplateRevision.builder().template(template).build();
        ResumeVersion version = ResumeVersion.builder().versionNo(2).templateRevision(revision).build();
        Resume resume = Resume.builder().id(9L).title("CV Backend").currentVersion(version).build();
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
    void versionSearchStaysWithinOwnedResume() {
        ResumeRepository resumes = mock(ResumeRepository.class);
        ResumeVersionRepository versions = mock(ResumeVersionRepository.class);
        UserService users = mock(UserService.class);
        ResumeService service = new ResumeServiceImpl(resumes, versions,
                mock(ResumeTemplateRepository.class), mock(ResumeTemplateRevisionRepository.class),
                mock(CommonFileRepository.class), mock(UserRepository.class), users, mock(ResumeChildStore.class));
        ResumeVersion current = ResumeVersion.builder().id(11L).versionNo(4)
                .templateRevision(ResumeTemplateRevision.builder().id(3L).build()).build();
        Resume owned = Resume.builder().id(9L).currentVersion(current).build();
        ResumeVersionFilterRequest filter = new ResumeVersionFilterRequest();
        filter.setMinVersionNo(2);
        filter.setMaxVersionNo(4);
        filter.setRestored(true);
        when(users.getCurrentUserLogin()).thenReturn(User.builder().id(7L).build());
        when(resumes.findByIdAndUser_Id(9L, 7L)).thenReturn(Optional.of(owned));
        when(versions.search(eq(9L), eq(2), eq(4), eq(true), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(current)));

        var result = service.searchVersions(9L, filter);

        assertEquals(1, result.getTotalItems());
        assertEquals(4, result.getItems().getFirst().getVersionNo());
        assertEquals(true, result.getItems().getFirst().isCurrent());
        verify(resumes).findByIdAndUser_Id(9L, 7L);
    }

    @Test
    void storesHtmlAndStructuredDataWithoutCheckingMarkers() {
        ResumeRepository resumes = mock(ResumeRepository.class);
        ResumeVersionRepository versions = mock(ResumeVersionRepository.class);
        ResumeTemplateRevisionRepository revisions = mock(ResumeTemplateRevisionRepository.class);
        UserService users = mock(UserService.class);
        ResumeChildStore children = mock(ResumeChildStore.class);
        ResumeService service = new ResumeServiceImpl(resumes, versions, mock(ResumeTemplateRepository.class),
                revisions, mock(CommonFileRepository.class), mock(UserRepository.class), users, children);

        User user = User.builder().id(7L).build();
        ResumeTemplate template = ResumeTemplate.builder().code("basic").active(true).build();
        ResumeTemplateRevision revision = ResumeTemplateRevision.builder().id(3L).template(template).build();
        ResumeVersion previous = ResumeVersion.builder().versionNo(1).templateRevision(revision).build();
        Resume resume = Resume.builder().id(9L).user(user).currentVersion(previous).build();
        when(users.getCurrentUserLogin()).thenReturn(user);
        when(resumes.findOwnedForUpdate(9L, 7L)).thenReturn(Optional.of(resume));
        when(revisions.findById(3L)).thenReturn(Optional.of(revision));
        when(versions.save(any(ResumeVersion.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(children.loadAll(any())).thenReturn(new ResumeChildrenDto(
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        String html = "<main><h1>CV tùy chỉnh</h1></main>";
        String summary = "  <p onclick=\"edit()\">Tóm tắt</p>\n";
        UpdateResumeRequest request = new UpdateResumeRequest(1, 3L, html,
                new ResumeProfileDto("A", null, null, null, null, null, null, null, null, summary),
                null, null, null, List.of(new ResumeSkillDto(null, "Java")),
                null, null, null, List.of(new ResumeSectionGroupDto("ACTIVITY", List.of(
                        new ResumeSectionItemDto(null, "Tình nguyện", null, null, null, null, null)))));

        var response = service.update(9L, request);

        ArgumentCaptor<ResumeVersion> saved = ArgumentCaptor.forClass(ResumeVersion.class);
        verify(versions).save(saved.capture());
        assertEquals(html, saved.getValue().getHtml());
        assertEquals(summary, saved.getValue().getSummary());
        assertEquals(html, response.getVersion().getHtml());
        verify(children).saveAll(any(), same(request));
        assertEquals(2, response.getVersion().getVersionNo());
        assertEquals(1, previous.getVersionNo());
        assertEquals(saved.getValue(), resume.getCurrentVersion());
    }

    @Test
    void duplicateCopiesHtmlAndStructuredRowsTogether() {
        ResumeRepository resumes = mock(ResumeRepository.class);
        ResumeVersionRepository versions = mock(ResumeVersionRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        UserService users = mock(UserService.class);
        ResumeChildStore children = mock(ResumeChildStore.class);
        ResumeService service = new ResumeServiceImpl(resumes, versions, mock(ResumeTemplateRepository.class),
                mock(ResumeTemplateRevisionRepository.class), mock(CommonFileRepository.class),
                userRepository, users, children);

        User user = User.builder().id(7L).build();
        String html = "<div class='cv-page' data-cv-format='1'><section data-section-code='PERSONAL'>A</section></div>";
        ResumeTemplateRevision revision = ResumeTemplateRevision.builder().id(3L).build();
        ResumeVersion sourceVersion = ResumeVersion.builder().id(11L).versionNo(2)
                .templateRevision(revision).html(html).fullName("A").build();
        Resume source = Resume.builder().id(9L).user(user).title("CV A").currentVersion(sourceVersion).build();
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
        when(versions.save(any(ResumeVersion.class))).thenAnswer(invocation -> {
            ResumeVersion copy = invocation.getArgument(0);
            copy.setId(22L);
            return copy;
        });
        when(children.loadAll(11L)).thenReturn(data);
        when(children.loadAll(22L)).thenReturn(data);

        var response = service.duplicate(9L, null);

        assertEquals(html, response.getVersion().getHtml());
        assertEquals("Portfolio", response.getVersion().getLinks().getFirst().getLabel());
        verify(children).saveAll(22L, data);
    }
}
