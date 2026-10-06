package org.backend.resume.service;

import org.backend.resume.dto.request.*;
import org.backend.resume.dto.response.ResumeSectionResponse;
import org.backend.resume.dto.response.ResumeTemplateResponse;
import org.backend.common.response.PageResponse;

public interface ResumeCatalogService {
    PageResponse<ResumeTemplateResponse> searchTemplates(boolean admin, ResumeTemplateFilterRequest request);
    ResumeTemplateResponse createTemplate(CreateResumeTemplateRequest request);
    ResumeTemplateResponse updateTemplate(Long id, UpdateResumeTemplateRequest request);
    ResumeTemplateResponse publish(Long id, PublishResumeTemplateRevisionRequest request);
    ResumeTemplateResponse setTemplateActive(Long id, boolean active);
    PageResponse<ResumeSectionResponse> searchSections(ResumeSectionFilterRequest request);
}
