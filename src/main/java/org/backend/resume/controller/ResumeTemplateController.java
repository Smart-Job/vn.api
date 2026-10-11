package org.backend.resume.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.resume.dto.request.ResumeTemplateFilterRequest;
import org.backend.resume.dto.response.ResumeTemplateResponse;
import org.backend.resume.dto.response.ResumeTemplateSummaryResponse;
import org.backend.resume.service.ResumeCatalogService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/resume-templates")
public class ResumeTemplateController {
    private final ResumeCatalogService service;

    @PostMapping("/search")
    public ResponseEntity<ApiResponse<PageResponse<ResumeTemplateSummaryResponse>>> search(
            @Valid @RequestBody(required = false) ResumeTemplateFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.searchTemplates(false, request), "RESUME_TEMPLATE_LIST_SUCCESS"));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ResumeTemplateResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.getTemplate(false, id), "RESUME_TEMPLATE_DETAIL_SUCCESS"));
    }
}
