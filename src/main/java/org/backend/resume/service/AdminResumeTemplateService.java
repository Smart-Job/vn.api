package org.backend.resume.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.backend.audit.AdminAuditService;
import org.backend.audit.AdminSnapshotToken;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.resume.dto.request.CreateResumeTemplateRequest;
import org.backend.resume.dto.request.ResumeTemplateFilterRequest;
import org.backend.resume.dto.request.admin.AdminUpdateResumeTemplateActiveRequest;
import org.backend.resume.dto.request.admin.AdminUpdateResumeTemplateRequest;
import org.backend.resume.dto.response.AdminResumeTemplateResponse;
import org.backend.resume.dto.response.ResumeTemplateResponse;
import org.backend.resume.dto.response.ResumeTemplateSummaryResponse;
import org.backend.resume.entity.ResumeTemplate;
import org.backend.resume.entity.ResumeTemplateRevision;
import org.backend.resume.permissions.ResumePermission;
import org.backend.resume.repository.ResumeTemplateRepository;
import org.backend.role.service.AdminAccessPolicy;
import org.backend.user.entity.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Admin edit/audit boundary. Public/candidate catalog service and response stay unchanged. */
@Service
public class AdminResumeTemplateService {
    private final ResumeCatalogService catalog;
    private final ResumeTemplateRepository templates;
    private final EntityManager entities;
    private final AdminAccessPolicy access;
    private final AdminAuditService audit;

    public AdminResumeTemplateService(
            ResumeCatalogService catalog,
            ResumeTemplateRepository templates,
            EntityManager entities,
            AdminAccessPolicy access,
            AdminAuditService audit) {
        this.catalog = catalog;
        this.templates = templates;
        this.entities = entities;
        this.access = access;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<ResumeTemplateSummaryResponse> searchTemplates(ResumeTemplateFilterRequest request) {
        access.requireAdmin(ResumePermission.RESUME_TEMPLATE_MANAGE);
        return catalog.searchTemplates(true, request);
    }

    @Transactional(readOnly = true)
    public AdminResumeTemplateResponse getTemplate(Long id) {
        access.requireAdmin(ResumePermission.RESUME_TEMPLATE_MANAGE);
        return response(require(id));
    }

    @Transactional
    public AdminResumeTemplateResponse createTemplate(CreateResumeTemplateRequest request) {
        User actor = access.beginMutation(ResumePermission.RESUME_TEMPLATE_MANAGE);
        ResumeTemplateResponse saved = catalog.createTemplate(request);
        templates.flush();
        ResumeTemplate template = require(saved.getId());
        entities.refresh(template);
        audit.record(actor, "RESUME_TEMPLATE_CREATE", "RESUME_TEMPLATE", template.getId(), Map.of(), snapshot(template));
        return response(template);
    }

    @Transactional
    public AdminResumeTemplateResponse updateTemplate(Long id, AdminUpdateResumeTemplateRequest request) {
        User actor = access.beginMutation(ResumePermission.RESUME_TEMPLATE_MANAGE);
        ResumeTemplate template = lockTemplate(id, request.getExpectedVersion());
        Map<String, Object> before = snapshot(template);
        catalog.updateTemplate(id, request);
        templates.flush();
        entities.refresh(template);
        audit.record(actor, "RESUME_TEMPLATE_UPDATE", "RESUME_TEMPLATE", id, before, snapshot(template));
        return response(template);
    }

    @Transactional
    public AdminResumeTemplateResponse setTemplateActive(Long id, AdminUpdateResumeTemplateActiveRequest request) {
        User actor = access.beginMutation(ResumePermission.RESUME_TEMPLATE_MANAGE);
        ResumeTemplate template = lockTemplate(id, request.getExpectedVersion());
        Boolean active = request.getActive();
        if (active == null) {
            throw new BadRequestException("active is required");
        }
        if (template.isActive() == active) {
            throw new ConflictException("Template already has the requested status");
        }

        Map<String, Object> before = snapshot(template);
        catalog.setTemplateActive(id, active);
        templates.flush();
        entities.refresh(template);
        audit.record(actor, "RESUME_TEMPLATE_STATUS_UPDATE", "RESUME_TEMPLATE", id, before, snapshot(template));
        return response(template);
    }

    private ResumeTemplate lockTemplate(Long id, Long expectedVersion) {
        ResumeTemplate template = templates.findForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.RESUME_TEMPLATE_NOT_FOUND));
        entities.refresh(template, LockModeType.PESSIMISTIC_WRITE);
        if (expectedVersion == null || expectedVersion < 0) {
            throw new BadRequestException("expectedVersion is required");
        }
        if (expectedVersion != version(template)) {
            throw new ConflictException("Template changed; reload before saving");
        }
        return template;
    }

    private ResumeTemplate require(Long id) {
        return templates.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.RESUME_TEMPLATE_NOT_FOUND));
    }

    public static Map<String, Object> snapshot(ResumeTemplate template) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("code", template.getCode());
        state.put("name", template.getName());
        state.put("nameEn", template.getNameEn());
        state.put("description", template.getDescription());
        state.put("descriptionEn", template.getDescriptionEn());
        state.put("active", template.isActive());
        ResumeTemplateRevision revision = template.getCurrentRevision();
        state.put("revisionId", revision == null ? null : revision.getId());
        state.put("revisionNo", revision == null ? null : revision.getRevisionNo());
        state.put("thumbnailFileId", revision == null ? null : revision.getThumbnailFileId());
        return state;
    }

    public static long version(ResumeTemplate template) {
        List<Object> fields = new ArrayList<>(snapshot(template).values());
        fields.add(template.getId());
        fields.add(template.getCreatedAt());
        fields.add(template.getLastModifiedAt());
        ResumeTemplateRevision revision = template.getCurrentRevision();
        fields.add(revision == null ? null : revision.getTemplateHtml());
        return AdminSnapshotToken.of(fields.toArray());
    }

    private AdminResumeTemplateResponse response(ResumeTemplate template) {
        return new AdminResumeTemplateResponse(ResumeTemplateResponse.from(template), version(template));
    }
}
