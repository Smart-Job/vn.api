package org.backend.interview.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.interview.dto.request.CancelInterviewRequest;
import org.backend.interview.dto.request.InterviewRequest;
import org.backend.interview.dto.request.InterviewFeedbackRequest;
import org.backend.interview.dto.request.InterviewFilterRequest;
import org.backend.interview.dto.request.RescheduleAcceptRequest;
import org.backend.interview.dto.request.RescheduleRejectRequest;
import org.backend.interview.dto.response.InterviewFeedbackResponse;
import org.backend.interview.dto.response.InterviewResponse;
import org.backend.interview.dto.response.JoinInterviewResponse;
import org.backend.interview.service.EmployerInterviewService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/employer")
@PreAuthorize("hasRole('EMPLOYER')")
@Tag(name = "[Employer] [Interview] APIs", description = "Employer interview scheduling endpoints")
public class EmployerInterviewController {
    private final EmployerInterviewService service;

    @PostMapping("/applications/{applicationId}/interviews")
    public ResponseEntity<ApiResponse<InterviewResponse>> create(@PathVariable Long applicationId,
            @Valid @RequestBody InterviewRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.create(applicationId, request), "INTERVIEW_CREATE_SUCCESS"));
    }

    @PostMapping("/interviews/search")
    public ResponseEntity<ApiResponse<PageResponse<InterviewResponse>>> search(
            @Valid @RequestBody(required = false) InterviewFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.search(request), "INTERVIEW_LIST_SUCCESS"));
    }

    @GetMapping("/interviews/{id}")
    public ResponseEntity<ApiResponse<InterviewResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.get(id), "INTERVIEW_DETAIL_SUCCESS"));
    }

    @PutMapping("/interviews/{id}")
    public ResponseEntity<ApiResponse<InterviewResponse>> update(@PathVariable Long id,
            @Valid @RequestBody InterviewRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.update(id, request), "INTERVIEW_UPDATE_SUCCESS"));
    }

    @PostMapping("/interviews/{id}/cancel")
    public ResponseEntity<ApiResponse<InterviewResponse>> cancel(@PathVariable Long id,
            @Valid @RequestBody CancelInterviewRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.cancel(id, request), "INTERVIEW_CANCEL_SUCCESS"));
    }

    @PostMapping("/interviews/{id}/reschedule-request/accept")
    public ResponseEntity<ApiResponse<InterviewResponse>> acceptReschedule(@PathVariable Long id,
            @Valid @RequestBody RescheduleAcceptRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.acceptReschedule(id, request),
                "INTERVIEW_RESCHEDULE_ACCEPT_SUCCESS"));
    }

    @PostMapping("/interviews/{id}/reschedule-request/reject")
    public ResponseEntity<ApiResponse<InterviewResponse>> rejectReschedule(@PathVariable Long id,
            @Valid @RequestBody RescheduleRejectRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.rejectReschedule(id, request),
                "INTERVIEW_RESCHEDULE_REJECT_SUCCESS"));
    }

    @PostMapping("/interviews/{id}/complete")
    public ResponseEntity<ApiResponse<InterviewResponse>> complete(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.complete(id), "INTERVIEW_COMPLETE_SUCCESS"));
    }

    @PostMapping("/interviews/{id}/no-show")
    public ResponseEntity<ApiResponse<InterviewResponse>> noShow(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.noShow(id), "INTERVIEW_NO_SHOW_SUCCESS"));
    }

    @PutMapping("/interviews/{id}/feedback")
    public ResponseEntity<ApiResponse<InterviewFeedbackResponse>> saveFeedback(@PathVariable Long id,
            @Valid @RequestBody InterviewFeedbackRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.saveFeedback(id, request), "INTERVIEW_FEEDBACK_SAVE_SUCCESS"));
    }

    @PostMapping("/interviews/{id}/join")
    public ResponseEntity<ApiResponse<JoinInterviewResponse>> join(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.join(id), "INTERVIEW_JOIN_SUCCESS"));
    }
}
