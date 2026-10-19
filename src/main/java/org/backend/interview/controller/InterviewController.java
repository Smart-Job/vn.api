package org.backend.interview.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.interview.dto.request.DeclineInterviewRequest;
import org.backend.interview.dto.request.InterviewFilterRequest;
import org.backend.interview.dto.request.RescheduleRequestCreateRequest;
import org.backend.interview.dto.response.InterviewResponse;
import org.backend.interview.dto.response.JoinInterviewResponse;
import org.backend.interview.service.InterviewService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/interviews")
@PreAuthorize("hasRole('JOB_SEEKER')")
@Tag(name = "[Job Seeker] [Interview] APIs", description = "Candidate interview endpoints")
public class InterviewController {
    private final InterviewService service;

    @PostMapping("/search")
    public ResponseEntity<ApiResponse<PageResponse<InterviewResponse>>> search(
            @Valid @RequestBody(required = false) InterviewFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.search(request), "INTERVIEW_LIST_SUCCESS"));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<InterviewResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.get(id), "INTERVIEW_DETAIL_SUCCESS"));
    }

    @PostMapping("/{id}/confirm")
    public ResponseEntity<ApiResponse<InterviewResponse>> confirm(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.confirm(id), "INTERVIEW_CONFIRM_SUCCESS"));
    }

    @PostMapping("/{id}/decline")
    public ResponseEntity<ApiResponse<InterviewResponse>> decline(@PathVariable Long id,
            @Valid @RequestBody DeclineInterviewRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.decline(id, request), "INTERVIEW_DECLINE_SUCCESS"));
    }

    @PostMapping("/{id}/reschedule-request")
    public ResponseEntity<ApiResponse<InterviewResponse>> requestReschedule(@PathVariable Long id,
            @Valid @RequestBody RescheduleRequestCreateRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.requestReschedule(id, request),
                "INTERVIEW_RESCHEDULE_REQUEST_SUCCESS"));
    }

    @PostMapping("/{id}/reschedule-request/withdraw")
    public ResponseEntity<ApiResponse<InterviewResponse>> withdrawReschedule(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.withdrawReschedule(id),
                "INTERVIEW_RESCHEDULE_WITHDRAW_SUCCESS"));
    }

    @PostMapping("/{id}/join")
    public ResponseEntity<ApiResponse<JoinInterviewResponse>> join(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.join(id), "INTERVIEW_JOIN_SUCCESS"));
    }
}
