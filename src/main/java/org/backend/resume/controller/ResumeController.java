package org.backend.resume.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.resume.dto.request.*;
import org.backend.resume.dto.response.ResumeDetailResponse;
import org.backend.resume.dto.response.ResumeSummaryResponse;
import org.backend.resume.dto.response.ResumeVersionListResponse;
import org.backend.resume.dto.response.ResumeVersionResponse;
import org.backend.resume.service.ResumeService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/resumes")
@PreAuthorize("hasRole('JOB_SEEKER')")
public class ResumeController {
    private final ResumeService service;

    @PostMapping("/search")
    public ResponseEntity<ApiResponse<PageResponse<ResumeSummaryResponse>>> search(
            @Valid @RequestBody(required = false) ResumeFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.search(request), "RESUME_LIST_SUCCESS"));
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

    @PostMapping("/{id}/versions/search")
    public ResponseEntity<ApiResponse<PageResponse<ResumeVersionListResponse>>> searchVersions(
            @PathVariable Long id, @Valid @RequestBody(required = false) ResumeVersionFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.searchVersions(id, request), "RESUME_VERSION_LIST_SUCCESS"));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ResumeDetailResponse>> update(@PathVariable Long id,
            @Valid @RequestBody UpdateResumeRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.update(id, request), "RESUME_SAVE_SUCCESS"));
    }

    @GetMapping("/{id}/versions/{versionNo}")
    public ResponseEntity<ApiResponse<ResumeVersionResponse>> version(@PathVariable Long id, @PathVariable int versionNo) {
        return ResponseEntity.ok(ApiResponse.success(service.version(id, versionNo), "RESUME_DETAIL_SUCCESS"));
    }

    @PostMapping("/{id}/versions/{versionNo}/restore")
    public ResponseEntity<ApiResponse<ResumeDetailResponse>> restore(@PathVariable Long id, @PathVariable int versionNo,
            @Valid @RequestBody RestoreResumeRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.restore(id, versionNo, request), "RESUME_RESTORE_SUCCESS"));
    }
}
