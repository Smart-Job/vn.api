package org.backend.resume.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
@RequestMapping("/api/v1/admin/resume-templates")
@PreAuthorize("hasAuthority('resume_template_manage')")
@Tag(name = "[Admin] [CV Template] APIs", description = "System CV templates only; no access to individual CV content.")
public class AdminResumeTemplateController {
    private final AdminResumeTemplateService service;

    public AdminResumeTemplateController(AdminResumeTemplateService service) {
        this.service = service;
    }

    @Operation(summary = "Search CV templates", description = "Search system templates, including inactive ones. List results omit templateHtml; use the detail API to read it.")
    @PostMapping("/search")
    public ResponseEntity<ApiResponse<PageResponse<ResumeTemplateSummaryResponse>>> search(
            @Valid @RequestBody(required = false) ResumeTemplateFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.searchTemplates(request), "RESUME_TEMPLATE_LIST_SUCCESS"));
    }

    @Operation(summary = "Get CV template", description = "Read HTML, revision, thumbnail reference and the version required for updates. Does not read individual CVs.")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<AdminResumeTemplateResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.getTemplate(id), "RESUME_TEMPLATE_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Create CV template", description = "Create a unique template code and its first content revision. HTML is required.")
    @PostMapping
    public ResponseEntity<ApiResponse<AdminResumeTemplateResponse>> create(@Valid @RequestBody CreateResumeTemplateRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.createTemplate(request), "RESUME_TEMPLATE_SAVE_SUCCESS"));
    }

    @Operation(summary = "Update CV template", description = "Requires expectedVersion. Content changes create a new revision; existing CV revisions are preserved.")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<AdminResumeTemplateResponse>> update(@PathVariable Long id,
            @Valid @RequestBody AdminUpdateResumeTemplateRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.updateTemplate(id, request), "RESUME_TEMPLATE_SAVE_SUCCESS"));
    }

    @Operation(summary = "Activate or deactivate CV template", description = "Requires expectedVersion and active. Disabling prevents new selection without deleting existing CVs.")
    @PatchMapping("/{id}/active")
    public ResponseEntity<ApiResponse<AdminResumeTemplateResponse>> setActive(@PathVariable Long id,
            @Valid @RequestBody AdminUpdateResumeTemplateActiveRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.setTemplateActive(id, request), "RESUME_TEMPLATE_SAVE_SUCCESS"));
    }
}
