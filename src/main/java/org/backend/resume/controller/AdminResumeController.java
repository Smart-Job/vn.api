package org.backend.resume.controller;

import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.resume.dto.response.ResumeDetailResponse;
import org.backend.resume.dto.response.ResumeSummaryResponse;
import org.backend.resume.service.AdminResumeService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/users/{userId}/resumes")
public class AdminResumeController {

    private final AdminResumeService adminResumeService;

    @GetMapping
    @PreAuthorize("hasAuthority('resume_admin_read')")
    public ResponseEntity<ApiResponse<List<ResumeSummaryResponse>>> getUserResumes(@PathVariable Long userId) {
        return ResponseEntity.ok(ApiResponse.success(
                adminResumeService.getUserResumes(userId),
                "ADMIN_USER_RESUME_LIST_SUCCESS"));
    }

    @GetMapping("/{resumeId}")
    @PreAuthorize("hasAuthority('resume_admin_read')")
    public ResponseEntity<ApiResponse<ResumeDetailResponse>> getUserResume(
            @PathVariable Long userId,
            @PathVariable Long resumeId) {
        return ResponseEntity.ok(ApiResponse.success(
                adminResumeService.getUserResume(userId, resumeId),
                "ADMIN_USER_RESUME_DETAIL_SUCCESS"));
    }
}
