package org.backend.resume.service;

import org.backend.file.repository.CommonFileRepository;
import org.backend.resume.dto.request.CreateResumeTemplateRequest;
import org.backend.resume.dto.request.ResumeSectionFilterRequest;
import org.backend.resume.dto.request.ResumeTemplateFilterRequest;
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


import static org.junit.jupiter.api.Assertions.assertEquals;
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
    void publicTemplateSearchAlwaysFiltersActiveAndReturnsPageMetadata() {
        ResumeTemplateFilterRequest filter = new ResumeTemplateFilterRequest();
        filter.setKeyword("  BASIC  ");
        filter.setActive(false);
        filter.setPage(1);
        filter.setSize(1);
        ResumeTemplate template = ResumeTemplate.builder().id(4L).code("basic").name("Basic").active(true).build();
        when(templates.search(eq("basic"), eq(true), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(template), PageRequest.of(1, 1), 2));

        var result = service.searchTemplates(false, filter);

        assertEquals(1, result.getPage());
        assertEquals(2, result.getTotalItems());
        assertEquals("basic", result.getItems().getFirst().getCode());
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(templates).search(eq("basic"), eq(true), pageable.capture());
        assertEquals(1, pageable.getValue().getPageNumber());
        assertEquals(1, pageable.getValue().getPageSize());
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
