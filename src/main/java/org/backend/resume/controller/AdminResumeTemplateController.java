package org.backend.resume.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.resume.dto.request.*;
import org.backend.resume.dto.response.AdminResumeTemplateResponse;
import org.backend.resume.dto.request.admin.AdminUpdateResumeTemplateRequest;
import org.backend.resume.dto.request.admin.AdminUpdateResumeTemplateActiveRequest;
import org.backend.resume.dto.response.ResumeTemplateSummaryResponse;
import org.backend.resume.service.AdminResumeTemplateService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/resume-templates")
@PreAuthorize("hasAuthority('resume_template_manage')")
public class AdminResumeTemplateController {
    private final AdminResumeTemplateService service;

    @PostMapping("/search")
    public ResponseEntity<ApiResponse<PageResponse<ResumeTemplateSummaryResponse>>> search(
            @Valid @RequestBody(required = false) ResumeTemplateFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.searchTemplates(request), "RESUME_TEMPLATE_LIST_SUCCESS"));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<AdminResumeTemplateResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.getTemplate(id), "RESUME_TEMPLATE_DETAIL_SUCCESS"));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<AdminResumeTemplateResponse>> create(@Valid @RequestBody CreateResumeTemplateRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.createTemplate(request), "RESUME_TEMPLATE_SAVE_SUCCESS"));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<AdminResumeTemplateResponse>> update(@PathVariable Long id,
            @Valid @RequestBody AdminUpdateResumeTemplateRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.updateTemplate(id, request), "RESUME_TEMPLATE_SAVE_SUCCESS"));
    }

    @PatchMapping("/{id}/active")
    public ResponseEntity<ApiResponse<AdminResumeTemplateResponse>> setActive(@PathVariable Long id,
            @Valid @RequestBody AdminUpdateResumeTemplateActiveRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.setTemplateActive(id, request), "RESUME_TEMPLATE_SAVE_SUCCESS"));
    }
}
