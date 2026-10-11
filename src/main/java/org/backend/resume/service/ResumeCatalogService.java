package org.backend.resume.service;

import org.backend.resume.dto.request.*;
import org.backend.resume.dto.response.ResumeSectionResponse;
import org.backend.resume.dto.response.ResumeTemplateResponse;
import org.backend.resume.dto.response.ResumeTemplateSummaryResponse;
import org.backend.common.response.PageResponse;

public interface ResumeCatalogService {
    PageResponse<ResumeTemplateSummaryResponse> searchTemplates(boolean admin, ResumeTemplateFilterRequest request);
    ResumeTemplateResponse getTemplate(boolean admin, Long id);
    ResumeTemplateResponse createTemplate(CreateResumeTemplateRequest request);
    ResumeTemplateResponse updateTemplate(Long id, UpdateResumeTemplateRequest request);
    ResumeTemplateResponse setTemplateActive(Long id, boolean active);
    PageResponse<ResumeSectionResponse> searchSections(ResumeSectionFilterRequest request);
}
