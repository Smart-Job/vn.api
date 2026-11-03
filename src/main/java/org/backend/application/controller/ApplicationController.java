package org.backend.application.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.application.dto.request.ApplicationFilterRequest;
import org.backend.application.dto.request.ChangeApplicationResumeRequest;
import org.backend.application.dto.request.RespondOfferRequest;
import org.backend.application.dto.request.SubmitApplicationRequest;
import org.backend.application.dto.request.WithdrawApplicationRequest;
import org.backend.application.dto.response.ApplicationResponse;
import org.backend.application.dto.response.ApplyEligibilityResponse;
import org.backend.application.service.ApplicationService;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.resume.dto.response.ResumeContentResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
@PreAuthorize("hasRole('JOB_SEEKER')")
@Tag(name = "[Job Seeker] [Application] APIs", description = "Candidate application endpoints")
public class ApplicationController {
    private final ApplicationService service;

    @GetMapping("/posts/{postId}/apply-eligibility")
    public ResponseEntity<ApiResponse<ApplyEligibilityResponse>> checkEligibility(@PathVariable Long postId) {
        return ResponseEntity.ok(ApiResponse.success(service.checkEligibility(postId), "APPLICATION_ELIGIBILITY_SUCCESS"));
    }

    @PostMapping("/posts/{postId}/applications")
    public ResponseEntity<ApiResponse<ApplicationResponse>> submit(@PathVariable Long postId,
            @Valid @RequestBody SubmitApplicationRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.submit(postId, request), "APPLICATION_SUBMIT_SUCCESS"));
    }

    @PostMapping("/applications/search")
    public ResponseEntity<ApiResponse<PageResponse<ApplicationResponse>>> search(
            @Valid @RequestBody(required = false) ApplicationFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.search(request), "APPLICATION_LIST_SUCCESS"));
    }

    @GetMapping("/applications/{id}")
    public ResponseEntity<ApiResponse<ApplicationResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.get(id), "APPLICATION_DETAIL_SUCCESS"));
    }

    @GetMapping("/applications/{id}/resume")
    public ResponseEntity<ApiResponse<ResumeContentResponse>> resume(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.resume(id), "APPLICATION_RESUME_SUCCESS"));
    }

    @PatchMapping("/applications/{id}/resume")
    public ResponseEntity<ApiResponse<ApplicationResponse>> changeResume(@PathVariable Long id,
            @Valid @RequestBody ChangeApplicationResumeRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.changeResume(id, request), "APPLICATION_RESUME_CHANGE_SUCCESS"));
    }

    @PostMapping("/applications/{id}/withdraw")
    public ResponseEntity<ApiResponse<ApplicationResponse>> withdraw(@PathVariable Long id,
            @Valid @RequestBody WithdrawApplicationRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.withdraw(id, request), "APPLICATION_WITHDRAW_SUCCESS"));
    }

    @PostMapping("/applications/{id}/offer/accept")
    public ResponseEntity<ApiResponse<ApplicationResponse>> acceptOffer(@PathVariable Long id,
            @Valid @RequestBody RespondOfferRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.acceptOffer(id, request), "APPLICATION_OFFER_ACCEPT_SUCCESS"));
    }

    @PostMapping("/applications/{id}/offer/decline")
    public ResponseEntity<ApiResponse<ApplicationResponse>> declineOffer(@PathVariable Long id,
            @Valid @RequestBody RespondOfferRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.declineOffer(id, request), "APPLICATION_OFFER_DECLINE_SUCCESS"));
    }
}
