package org.backend.resume.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.resume.dto.request.*;
import org.backend.resume.dto.response.ResumeDetailResponse;
import org.backend.resume.dto.response.ResumeDraftResponse;
import org.backend.resume.dto.response.ResumeSummaryResponse;
import org.backend.resume.service.ResumeParseService;
import org.backend.resume.service.ResumeService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/resumes")
@PreAuthorize("hasRole('JOB_SEEKER')")
public class ResumeController {
    private final ResumeService service;
    private final ResumeParseService parseService;

    @PostMapping("/search")
    public ResponseEntity<ApiResponse<PageResponse<ResumeSummaryResponse>>> search(
            @Valid @RequestBody(required = false) ResumeFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.search(request), "RESUME_LIST_SUCCESS"));
    }

    /** Reads an uploaded CV (PDF/DOCX) into a draft for the builder; nothing is saved. */
    @PostMapping(value = "/parse", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<ResumeDraftResponse>> parse(@RequestPart("file") MultipartFile file) {
        return ResponseEntity.ok(ApiResponse.success(parseService.parse(file), "RESUME_PARSE_SUCCESS"));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ResumeDetailResponse>> create(@Valid @RequestBody CreateResumeRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.create(request), "RESUME_CREATE_SUCCESS"));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ResumeDetailResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.get(id), "RESUME_DETAIL_SUCCESS"));
    }

    @PatchMapping("/{id}/title")
    public ResponseEntity<ApiResponse<ResumeDetailResponse>> rename(@PathVariable Long id,
            @Valid @RequestBody RenameResumeRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.rename(id, request), "RESUME_UPDATE_SUCCESS"));
    }

    @PatchMapping("/{id}/primary")
    public ResponseEntity<ApiResponse<ResumeDetailResponse>> setPrimary(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.setPrimary(id), "RESUME_UPDATE_SUCCESS"));
    }

    @PostMapping("/{id}/duplicate")
    public ResponseEntity<ApiResponse<ResumeDetailResponse>> duplicate(@PathVariable Long id,
            @RequestBody(required = false) DuplicateResumeRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.duplicate(id, request), "RESUME_CREATE_SUCCESS"));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.ok(ApiResponse.successVoid("RESUME_DELETE_SUCCESS"));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ResumeDetailResponse>> update(@PathVariable Long id,
            @Valid @RequestBody UpdateResumeRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.update(id, request), "RESUME_SAVE_SUCCESS"));
    }
}
