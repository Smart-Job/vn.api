package org.backend.resume.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.backend.audit.AdminAuditService;
import org.backend.audit.AdminSnapshotToken;
import org.backend.common.exception.*;
import org.backend.common.response.PageResponse;
import org.backend.resume.dto.request.*;
import org.backend.resume.dto.request.admin.*;
import org.backend.resume.dto.response.*;
import org.backend.resume.entity.ResumeTemplate;
import org.backend.resume.permissions.ResumePermission;
import org.backend.resume.repository.ResumeTemplateRepository;
import org.backend.role.service.AdminAccessPolicy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

/** Admin edit/audit boundary. Public/candidate catalog service and response stay unchanged. */
@Service @RequiredArgsConstructor
public class AdminResumeTemplateService {
    private final ResumeCatalogService catalog;
    private final ResumeTemplateRepository templates;
    private final EntityManager entities;
    private final AdminAccessPolicy access;
    private final AdminAuditService audit;

    @Transactional(readOnly=true)
    public PageResponse<ResumeTemplateSummaryResponse> searchTemplates(ResumeTemplateFilterRequest request) {
        access.requireAdmin(ResumePermission.RESUME_TEMPLATE_MANAGE);
        return catalog.searchTemplates(true,request);
    }
    @Transactional(readOnly=true)
    public AdminResumeTemplateResponse getTemplate(Long id) {
        access.requireAdmin(ResumePermission.RESUME_TEMPLATE_MANAGE);
        return response(require(id));
    }
    @Transactional
    public AdminResumeTemplateResponse createTemplate(CreateResumeTemplateRequest request) {
        var actor=access.beginMutation(ResumePermission.RESUME_TEMPLATE_MANAGE);
        var saved=catalog.createTemplate(request);
        templates.flush();
        var template=require(saved.getId());entities.refresh(template);
        audit.record(actor,"RESUME_TEMPLATE_CREATE","RESUME_TEMPLATE",template.getId(),Map.of(),snapshot(template));
        return response(template);
    }
    @Transactional
    public AdminResumeTemplateResponse updateTemplate(Long id,AdminUpdateResumeTemplateRequest request) {
        var actor=access.beginMutation(ResumePermission.RESUME_TEMPLATE_MANAGE);
        var template=locked(id,request.getExpectedVersion());
        var before=snapshot(template);
        catalog.updateTemplate(id,request);
        templates.flush();entities.refresh(template);
        audit.record(actor,"RESUME_TEMPLATE_UPDATE","RESUME_TEMPLATE",id,before,snapshot(template));
        return response(template);
    }
    @Transactional
    public AdminResumeTemplateResponse setTemplateActive(Long id,AdminUpdateResumeTemplateActiveRequest request) {
        var actor=access.beginMutation(ResumePermission.RESUME_TEMPLATE_MANAGE);
        var template=locked(id,request.getExpectedVersion());
        if(request.getActive()==null)throw new BadRequestException("active is required");
        if(template.isActive()==request.getActive())throw new ConflictException("Template already has the requested status");
        var before=snapshot(template);
        catalog.setTemplateActive(id,request.getActive());
        templates.flush();entities.refresh(template);
        audit.record(actor,"RESUME_TEMPLATE_STATUS_UPDATE","RESUME_TEMPLATE",id,before,snapshot(template));
        return response(template);
    }
    private ResumeTemplate locked(Long id,Long expected) {
        var template=templates.findForUpdate(id).orElseThrow(()->new ResourceNotFoundException(ErrorMessage.RESUME_TEMPLATE_NOT_FOUND));
        entities.refresh(template,LockModeType.PESSIMISTIC_WRITE);
        if(expected==null||expected<0)throw new BadRequestException("expectedVersion is required");
        if(expected!=version(template))throw new ConflictException("Template changed; reload before saving");
        return template;
    }
    private ResumeTemplate require(Long id) {
        return templates.findById(id).orElseThrow(()->new ResourceNotFoundException(ErrorMessage.RESUME_TEMPLATE_NOT_FOUND));
    }
    public static Map<String,Object> snapshot(ResumeTemplate t) {
        var state=new LinkedHashMap<String,Object>();
        state.put("code",t.getCode());state.put("name",t.getName());state.put("nameEn",t.getNameEn());
        state.put("description",t.getDescription());state.put("descriptionEn",t.getDescriptionEn());state.put("active",t.isActive());
        var revision=t.getCurrentRevision();
        state.put("revisionId",revision==null?null:revision.getId());state.put("revisionNo",revision==null?null:revision.getRevisionNo());
        state.put("thumbnailFileId",revision==null?null:revision.getThumbnailFileId());
        return state;
    }
    public static long version(ResumeTemplate t) {
        var fields=new ArrayList<Object>(snapshot(t).values());
        fields.add(t.getId());fields.add(t.getCreatedAt());fields.add(t.getLastModifiedAt());
        fields.add(t.getCurrentRevision()==null?null:t.getCurrentRevision().getTemplateHtml());
        return AdminSnapshotToken.of(fields.toArray());
    }
    private AdminResumeTemplateResponse response(ResumeTemplate template) {
        return new AdminResumeTemplateResponse(ResumeTemplateResponse.from(template),version(template));
    }
}
