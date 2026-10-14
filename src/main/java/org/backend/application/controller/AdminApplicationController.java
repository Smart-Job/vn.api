package org.backend.application.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.application.dto.request.ApplicationFilterRequest;
import org.backend.application.dto.response.ApplicationHistoryResponse;
import org.backend.application.dto.response.ApplicationNoteResponse;
import org.backend.application.dto.response.ApplicationResponse;
import org.backend.application.service.AdminApplicationService;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.resume.dto.response.ResumeContentResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/applications")
@PreAuthorize("hasAuthority('application_admin_read')")
@Tag(name = "[Admin] [Application] APIs", description = "Application monitoring endpoints for Admin")
public class AdminApplicationController {

    private final AdminApplicationService service;

    @PostMapping("/search")
    public ResponseEntity<ApiResponse<PageResponse<ApplicationResponse>>> search(
            @Valid @RequestBody(required = false) ApplicationFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.search(request), "APPLICATION_LIST_SUCCESS"));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ApplicationResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.get(id), "APPLICATION_DETAIL_SUCCESS"));
    }

    @GetMapping("/{id}/resume")
    public ResponseEntity<ApiResponse<ResumeContentResponse>> resume(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.resume(id), "APPLICATION_RESUME_SUCCESS"));
    }

    @GetMapping("/{id}/histories")
    public ResponseEntity<ApiResponse<List<ApplicationHistoryResponse>>> histories(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.histories(id), "APPLICATION_HISTORY_SUCCESS"));
    }

    @GetMapping("/{id}/notes")
    public ResponseEntity<ApiResponse<List<ApplicationNoteResponse>>> notes(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.notes(id), "APPLICATION_NOTE_LIST_SUCCESS"));
    }
}
