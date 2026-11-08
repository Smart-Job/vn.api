package org.backend.resume.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.common.cache.CacheConfig;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.file.enums.FileType;
import org.backend.file.repository.CommonFileRepository;
import org.backend.resume.dto.request.*;
import org.backend.resume.dto.response.ResumeSectionResponse;
import org.backend.resume.dto.response.ResumeTemplateResponse;
import org.backend.resume.dto.response.ResumeTemplateSummaryResponse;
import org.backend.resume.enums.ResumeSectionCode;
import org.backend.resume.entity.*;
import org.backend.resume.repository.*;
import org.backend.resume.service.ResumeCatalogService;
import org.backend.resume.util.ResumePagination;
import org.springframework.data.domain.PageImpl;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ResumeCatalogServiceImpl implements ResumeCatalogService {
    private final ResumeTemplateRepository templateRepository;
    private final ResumeTemplateRevisionRepository revisionRepository;
    private final CommonFileRepository fileRepository;

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheConfig.PUBLIC_TEMPLATE_SEARCH, condition = "!#p0",
            key = "T(org.backend.common.cache.CacheKeys).publicTemplateSearch(#p1)")
    public PageResponse<ResumeTemplateSummaryResponse> searchTemplates(boolean admin, ResumeTemplateFilterRequest request) {
        ResumeTemplateFilterRequest filter = request == null ? new ResumeTemplateFilterRequest() : request;
        org.backend.common.dto.BaseFilter.validateRange(filter.getCreatedFrom(), filter.getCreatedTo(), "createdFrom/createdTo");
        Boolean active = admin ? filter.getActive() : Boolean.TRUE;
        return PageResponse.from(templateRepository.search(
                ResumePagination.keyword(filter.getKeyword()), active,
                filter.getCreatedFrom(), filter.getCreatedTo(),
                ResumePagination.pageable(filter, Sort.by(Sort.Direction.ASC, "id")))
                .map(ResumeTemplateSummaryResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheConfig.PUBLIC_TEMPLATE_DETAIL, condition = "!#p0",
            key = "T(org.backend.common.cache.CacheKeys).publicTemplate(#p1)")
    public ResumeTemplateResponse getTemplate(boolean admin, Long id) {
        // Job seekers only see active templates; a disabled one is reported as not found.
        var template = admin ? templateRepository.findById(id) : templateRepository.findByIdAndActiveTrue(id);
        return ResumeTemplateResponse.from(template
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.RESUME_TEMPLATE_NOT_FOUND)));
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_TEMPLATE_SEARCH, CacheConfig.PUBLIC_TEMPLATE_DETAIL}, allEntries = true)
    public ResumeTemplateResponse createTemplate(CreateResumeTemplateRequest request) {
        if (templateRepository.existsByCode(request.getCode())) throw new ConflictException(ErrorMessage.RESUME_TEMPLATE_CODE_EXISTS);
        validateThumbnail(request.getThumbnailFileId());
        ResumeTemplate template = templateRepository.save(ResumeTemplate.builder()
                .code(request.getCode()).name(request.getName().trim()).nameEn(request.getNameEn())
                .description(request.getDescription()).descriptionEn(request.getDescriptionEn())
                .active(request.getActive() == null || request.getActive()).build());
        ResumeTemplateRevision revision = revisionRepository.save(ResumeTemplateRevision.builder()
                .template(template).revisionNo(1).templateHtml(request.getTemplateHtml())
                .thumbnailFileId(request.getThumbnailFileId()).build());
        template.setCurrentRevision(revision);
        return ResumeTemplateResponse.from(templateRepository.save(template));
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_TEMPLATE_SEARCH, CacheConfig.PUBLIC_TEMPLATE_DETAIL}, allEntries = true)
    public ResumeTemplateResponse updateTemplate(Long id, UpdateResumeTemplateRequest request) {
        ResumeTemplate template = templateRepository.findForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.RESUME_TEMPLATE_NOT_FOUND));
        template.setName(request.getName().trim());
        template.setNameEn(request.getNameEn());
        template.setDescription(request.getDescription());
        template.setDescriptionEn(request.getDescriptionEn());
        if (request.getActive() != null) template.setActive(request.getActive());

        // Only a changed HTML/thumbnail creates a new revision; resumes keep the revision they were built on.
        ResumeTemplateRevision current = template.getCurrentRevision();
        boolean contentChanged = current == null
                || !Objects.equals(current.getTemplateHtml(), request.getTemplateHtml())
                || !Objects.equals(current.getThumbnailFileId(), request.getThumbnailFileId());
        if (contentChanged) {
            validateThumbnail(request.getThumbnailFileId());
            int next = current == null ? 1 : current.getRevisionNo() + 1;
            template.setCurrentRevision(revisionRepository.save(ResumeTemplateRevision.builder()
                    .template(template).revisionNo(next).templateHtml(request.getTemplateHtml())
                    .thumbnailFileId(request.getThumbnailFileId()).build()));
        }
        return ResumeTemplateResponse.from(template);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_TEMPLATE_SEARCH, CacheConfig.PUBLIC_TEMPLATE_DETAIL}, allEntries = true)
    public ResumeTemplateResponse setTemplateActive(Long id, boolean active) {
        ResumeTemplate template = requireTemplate(id);
        template.setActive(active);
        return ResumeTemplateResponse.from(template);
    }

    @Override
    public PageResponse<ResumeSectionResponse> searchSections(ResumeSectionFilterRequest request) {
        ResumeSectionFilterRequest filter = request == null ? new ResumeSectionFilterRequest() : request;
        String keyword = ResumePagination.keyword(filter.getKeyword());
        String kind = filter.getKind();
        List<ResumeSectionResponse> matched = Arrays.stream(ResumeSectionCode.values())
                .filter(section -> kind == null || kind.equals(section.isGeneric() ? "GENERIC" : "SYSTEM"))
                .filter(section -> keyword == null
                        || section.name().toLowerCase(Locale.ROOT).contains(keyword)
                        || section.getNameVi().toLowerCase(Locale.ROOT).contains(keyword)
                        || section.getNameEn().toLowerCase(Locale.ROOT).contains(keyword))
                .map(ResumeSectionResponse::from)
                .toList();
        Pageable pageable = ResumePagination.pageable(filter, Sort.unsorted());
        int start = (int) Math.min(pageable.getOffset(), matched.size());
        int end = Math.min(start + pageable.getPageSize(), matched.size());
        return PageResponse.from(new PageImpl<>(matched.subList(start, end), pageable, matched.size()));
    }

    private void validateThumbnail(Long id) {
        if (id == null) return;
        var file = fileRepository.findById(id)
                .orElseThrow(() -> new BadRequestException(ErrorMessage.RESUME_TEMPLATE_HTML_INVALID));
        if (!FileType.isImageFile(file.getType()) || file.getType() == FileType.RESUME_AVATAR) {
            throw new BadRequestException(ErrorMessage.RESUME_TEMPLATE_HTML_INVALID);
        }
    }

    private ResumeTemplate requireTemplate(Long id) {
        return templateRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.RESUME_TEMPLATE_NOT_FOUND));
    }

}
