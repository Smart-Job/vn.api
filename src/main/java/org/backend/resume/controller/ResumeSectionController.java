package org.backend.resume.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.resume.dto.request.ResumeSectionFilterRequest;
import org.backend.resume.dto.response.ResumeSectionResponse;
import org.backend.resume.service.ResumeCatalogService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/resume-sections")
public class ResumeSectionController {
    private final ResumeCatalogService service;

    @PostMapping("/search")
    public ResponseEntity<ApiResponse<PageResponse<ResumeSectionResponse>>> search(
            @Valid @RequestBody(required = false) ResumeSectionFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.searchSections(request), "RESUME_SECTION_LIST_SUCCESS"));
    }
}
