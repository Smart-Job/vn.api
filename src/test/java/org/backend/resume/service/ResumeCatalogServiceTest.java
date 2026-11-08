package org.backend.resume.service;

import org.backend.common.exception.ResourceNotFoundException;
import org.backend.file.repository.CommonFileRepository;
import org.backend.resume.dto.request.CreateResumeTemplateRequest;
import org.backend.resume.dto.request.ResumeSectionFilterRequest;
import org.backend.resume.dto.request.ResumeTemplateFilterRequest;
import org.backend.resume.dto.request.UpdateResumeTemplateRequest;
import org.backend.resume.entity.ResumeTemplate;
import org.backend.resume.entity.ResumeTemplateRevision;
import org.backend.resume.repository.ResumeTemplateRepository;
import org.backend.resume.repository.ResumeTemplateRevisionRepository;
import org.backend.resume.service.impl.ResumeCatalogServiceImpl;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ResumeCatalogServiceTest {
    private final ResumeTemplateRepository templates = mock(ResumeTemplateRepository.class);
    private final ResumeTemplateRevisionRepository revisions = mock(ResumeTemplateRevisionRepository.class);
    private final CommonFileRepository files = mock(CommonFileRepository.class);
    private final ResumeCatalogService service = new ResumeCatalogServiceImpl(
            templates, revisions, files);

    @Test
    void storesTemplateHtmlExactlyAsReceived() {
        String html = "<main><h1>Template tùy chỉnh</h1></main>";
        when(templates.save(any(ResumeTemplate.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(revisions.save(any(ResumeTemplateRevision.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.createTemplate(new CreateResumeTemplateRequest(
                "basic", "Basic", null, null, null, true, html, null));

        ArgumentCaptor<ResumeTemplateRevision> saved = ArgumentCaptor.forClass(ResumeTemplateRevision.class);
        verify(revisions).save(saved.capture());
        assertEquals(html, saved.getValue().getTemplateHtml());
        assertEquals(html, response.getTemplateHtml());
    }

    @Test
    void updateWithSameHtmlOnlyChangesMetadata() {
        ResumeTemplate template = templateWithRevision("<main>v1</main>", 7L);
        when(templates.findForUpdate(4L)).thenReturn(Optional.of(template));

        var response = service.updateTemplate(4L, new UpdateResumeTemplateRequest(
                " Basic 2 ", "Basic EN", null, null, false, "<main>v1</main>", 7L));

        verifyNoInteractions(revisions, files);
        assertEquals("Basic 2", template.getName());
        assertFalse(template.isActive());
        assertEquals(1, response.getRevisionNo());
    }

    @Test
    void updateWithChangedHtmlCreatesNextRevision() {
        ResumeTemplate template = templateWithRevision("<main>v1</main>", null);
        when(templates.findForUpdate(4L)).thenReturn(Optional.of(template));
        when(revisions.save(any(ResumeTemplateRevision.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.updateTemplate(4L, new UpdateResumeTemplateRequest(
                "Basic", null, null, null, null, "<main>v2</main>", null));

        assertEquals(2, response.getRevisionNo());
        assertEquals("<main>v2</main>", response.getTemplateHtml());
        assertTrue(template.isActive());
    }

    private ResumeTemplate templateWithRevision(String html, Long thumbnailFileId) {
        ResumeTemplate template = ResumeTemplate.builder().id(4L).code("basic").name("Basic").active(true).build();
        template.setCurrentRevision(ResumeTemplateRevision.builder()
                .template(template).revisionNo(1).templateHtml(html).thumbnailFileId(thumbnailFileId).build());
        return template;
    }

    @Test
    void publicTemplateSearchAlwaysFiltersActiveAndReturnsPageMetadata() {
        ResumeTemplateFilterRequest filter = new ResumeTemplateFilterRequest();
        filter.setKeyword("  BASIC  ");
        filter.setActive(false);
        filter.setPage(1);
        filter.setSize(1);
        ResumeTemplate template = ResumeTemplate.builder().id(4L).code("basic").name("Basic").active(true).build();
        when(templates.search(eq("basic"), eq(true), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(template), PageRequest.of(1, 1), 2));

        var result = service.searchTemplates(false, filter);

        assertEquals(1, result.getPage());
        assertEquals(2, result.getTotalItems());
        assertEquals("basic", result.getItems().getFirst().getCode());
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(templates).search(eq("basic"), eq(true), isNull(), isNull(), pageable.capture());
        assertEquals(1, pageable.getValue().getPageNumber());
        assertEquals(1, pageable.getValue().getPageSize());
    }

    @Test
    void adminTemplateSearchWithoutActiveFilterSearchesAllTemplates() {
        when(templates.search(isNull(), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        var result = service.searchTemplates(true, new ResumeTemplateFilterRequest());

        assertEquals(0, result.getTotalItems());
        verify(templates).search(isNull(), isNull(), isNull(), isNull(), any(Pageable.class));
    }

    @Test
    void publicTemplateDetailReturnsHtmlOfActiveTemplate() {
        ResumeTemplate template = templateWithRevision("<main>Basic</main>", 7L);
        when(templates.findByIdAndActiveTrue(4L)).thenReturn(Optional.of(template));

        var result = service.getTemplate(false, 4L);

        assertEquals("basic", result.getCode());
        assertEquals("<main>Basic</main>", result.getTemplateHtml());
        assertEquals(7L, result.getThumbnailFileId());
        verify(templates, never()).findById(any());
    }

    @Test
    void publicTemplateDetailHidesDisabledTemplate() {
        when(templates.findByIdAndActiveTrue(4L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.getTemplate(false, 4L));
    }

    @Test
    void adminTemplateDetailIncludesDisabledTemplate() {
        ResumeTemplate template = templateWithRevision("<main>Old</main>", null);
        template.setActive(false);
        when(templates.findById(4L)).thenReturn(Optional.of(template));

        var result = service.getTemplate(true, 4L);

        assertFalse(result.isActive());
        assertEquals("<main>Old</main>", result.getTemplateHtml());
        verify(templates, never()).findByIdAndActiveTrue(any());
    }

    @Test
    void sectionSearchFiltersFixedCodesAndPaginates() {
        ResumeSectionFilterRequest filter = new ResumeSectionFilterRequest();
        filter.setKeyword("award");
        filter.setKind("GENERIC");
        filter.setSize(1);

        var result = service.searchSections(filter);

        assertEquals(1, result.getTotalItems());
        assertEquals("AWARD", result.getItems().getFirst().getCode());
    }
}
