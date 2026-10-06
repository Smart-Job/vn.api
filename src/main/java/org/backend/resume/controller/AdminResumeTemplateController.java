package org.backend.resume.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.resume.dto.request.*;
import org.backend.resume.dto.response.ResumeTemplateResponse;
import org.backend.resume.service.ResumeCatalogService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/resume-templates")
@PreAuthorize("hasAuthority('resume_template_manage')")
public class AdminResumeTemplateController {
    private final ResumeCatalogService service;

    @PostMapping("/search")
    public ResponseEntity<ApiResponse<PageResponse<ResumeTemplateResponse>>> search(
            @Valid @RequestBody(required = false) ResumeTemplateFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.searchTemplates(true, request), "RESUME_TEMPLATE_LIST_SUCCESS"));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ResumeTemplateResponse>> create(@Valid @RequestBody CreateResumeTemplateRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.createTemplate(request), "RESUME_TEMPLATE_SAVE_SUCCESS"));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ResumeTemplateResponse>> update(@PathVariable Long id,
            @Valid @RequestBody UpdateResumeTemplateRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.updateTemplate(id, request), "RESUME_TEMPLATE_SAVE_SUCCESS"));
    }

    @PostMapping("/{id}/revisions")
    public ResponseEntity<ApiResponse<ResumeTemplateResponse>> publish(@PathVariable Long id,
            @Valid @RequestBody PublishResumeTemplateRevisionRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.publish(id, request), "RESUME_TEMPLATE_SAVE_SUCCESS"));
    }

    @PatchMapping("/{id}/active")
    public ResponseEntity<ApiResponse<ResumeTemplateResponse>> setActive(@PathVariable Long id,
            @Valid @RequestBody UpdateResumeTemplateActiveRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.setTemplateActive(id, request.getActive()), "RESUME_TEMPLATE_SAVE_SUCCESS"));
    }
}
