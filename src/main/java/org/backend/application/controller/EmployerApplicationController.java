package org.backend.application.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.application.dto.request.ApplicationFilterRequest;
import org.backend.application.dto.request.ApplicationNoteRequest;
import org.backend.application.dto.request.SendOfferRequest;
import org.backend.application.dto.request.UpdateApplicationStatusRequest;
import org.backend.application.dto.response.ApplicationHistoryResponse;
import org.backend.application.dto.response.ApplicationNoteResponse;
import org.backend.application.dto.response.ApplicationOverviewResponse;
import org.backend.application.dto.response.ApplicationResponse;
import org.backend.application.service.EmployerApplicationService;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.file.entity.CommonFile;
import org.backend.file.service.CommonFileService;
import org.backend.resume.dto.response.ResumeContentResponse;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/employer/applications")
@PreAuthorize("hasRole('EMPLOYER')")
@Tag(name = "[Employer] [Application] APIs", description = "Employer application processing endpoints")
public class EmployerApplicationController {
    private final EmployerApplicationService service;
    private final CommonFileService fileService;

    @PostMapping("/search")
    public ResponseEntity<ApiResponse<PageResponse<ApplicationResponse>>> search(
            @Valid @RequestBody(required = false) ApplicationFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.search(request), "APPLICATION_LIST_SUCCESS"));
    }

    @GetMapping("/posts/{postId}")
    public ResponseEntity<ApiResponse<PageResponse<ApplicationResponse>>> byPost(
            @PathVariable Long postId,
            @RequestParam(required = false) Integer recruitmentRound,
            @RequestParam(required = false) java.util.List<org.backend.application.enums.ApplicationStatus> statuses,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) java.time.Instant appliedFrom,
            @RequestParam(required = false) java.time.Instant appliedTo,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size) {
        ApplicationFilterRequest filter = new ApplicationFilterRequest();
        filter.setPostId(postId);
        filter.setRecruitmentRound(recruitmentRound);
        filter.setStatuses(statuses);
        filter.setKeyword(keyword);
        filter.setAppliedFrom(appliedFrom);
        filter.setAppliedTo(appliedTo);
        filter.setPage(page);
        filter.setSize(size);
        return ResponseEntity.ok(ApiResponse.success(service.search(filter), "APPLICATION_LIST_SUCCESS"));
    }

    @GetMapping("/overview")
    public ResponseEntity<ApiResponse<ApplicationOverviewResponse>> overview(
            @RequestParam(required = false) Long postId,
            @RequestParam(required = false) Integer recruitmentRound,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) java.time.Instant appliedFrom,
            @RequestParam(required = false) java.time.Instant appliedTo) {
        return ResponseEntity.ok(ApiResponse.success(
                service.overview(postId, recruitmentRound, keyword, appliedFrom, appliedTo),
                "APPLICATION_OVERVIEW_SUCCESS"));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ApplicationResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.get(id), "APPLICATION_DETAIL_SUCCESS"));
    }

    @GetMapping("/{id}/resume")
    public ResponseEntity<ApiResponse<ResumeContentResponse>> resume(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.resume(id), "APPLICATION_RESUME_SUCCESS"));
    }

    @GetMapping("/{id}/resume/source-file")
    public ResponseEntity<Resource> sourceFile(@PathVariable Long id,
                                               @RequestParam(defaultValue = "false") boolean download) {
        CommonFile file = service.sourceFile(id);
        Resource resource = fileService.loadAsResource(file);
        ContentDisposition disposition = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(file.getFileName(), StandardCharsets.UTF_8).build();
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(file.getContentType());
        } catch (IllegalArgumentException | NullPointerException exception) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok().contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(resource);
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<ApiResponse<ApplicationResponse>> updateStatus(@PathVariable Long id,
            @Valid @RequestBody UpdateApplicationStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.updateStatus(id, request), "APPLICATION_STATUS_UPDATE_SUCCESS"));
    }

    @PutMapping("/{id}/offer")
    public ResponseEntity<ApiResponse<ApplicationResponse>> sendOffer(@PathVariable Long id,
            @Valid @RequestBody SendOfferRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.sendOffer(id, request), "APPLICATION_OFFER_SEND_SUCCESS"));
    }

    @GetMapping("/{id}/histories")
    public ResponseEntity<ApiResponse<List<ApplicationHistoryResponse>>> histories(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.histories(id), "APPLICATION_HISTORY_SUCCESS"));
    }

    @GetMapping("/{id}/notes")
    public ResponseEntity<ApiResponse<List<ApplicationNoteResponse>>> notes(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(service.notes(id), "APPLICATION_NOTE_LIST_SUCCESS"));
    }

    @PostMapping("/{id}/notes")
    public ResponseEntity<ApiResponse<ApplicationNoteResponse>> createNote(@PathVariable Long id,
            @Valid @RequestBody ApplicationNoteRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.createNote(id, request), "APPLICATION_NOTE_SAVE_SUCCESS"));
    }

    @PutMapping("/{id}/notes/{noteId}")
    public ResponseEntity<ApiResponse<ApplicationNoteResponse>> updateNote(@PathVariable Long id,
            @PathVariable Long noteId, @Valid @RequestBody ApplicationNoteRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.updateNote(id, noteId, request), "APPLICATION_NOTE_SAVE_SUCCESS"));
    }

    @DeleteMapping("/{id}/notes/{noteId}")
    public ResponseEntity<ApiResponse<Void>> deleteNote(@PathVariable Long id, @PathVariable Long noteId) {
        service.deleteNote(id, noteId);
        return ResponseEntity.ok(ApiResponse.successVoid("APPLICATION_NOTE_DELETE_SUCCESS"));
    }
}
