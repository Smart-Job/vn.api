package org.backend.application.service;

import org.backend.application.dto.request.ApplicationFilterRequest;
import org.backend.application.dto.request.ApplicationNoteRequest;
import org.backend.application.dto.request.UpdateApplicationStatusRequest;
import org.backend.application.dto.response.ApplicationHistoryResponse;
import org.backend.application.dto.response.ApplicationNoteResponse;
import org.backend.application.dto.response.ApplicationOverviewResponse;
import org.backend.application.dto.response.ApplicationResponse;
import org.backend.common.response.PageResponse;
import org.backend.resume.dto.response.ResumeVersionResponse;

import java.util.List;

public interface EmployerApplicationService {
    PageResponse<ApplicationResponse> search(ApplicationFilterRequest request);
    ApplicationOverviewResponse overview(Long postId);
    ApplicationResponse get(Long id);
    ResumeVersionResponse resume(Long id);
    ApplicationResponse updateStatus(Long id, UpdateApplicationStatusRequest request);
    List<ApplicationHistoryResponse> histories(Long id);
    List<ApplicationNoteResponse> notes(Long id);
    ApplicationNoteResponse createNote(Long id, ApplicationNoteRequest request);
    ApplicationNoteResponse updateNote(Long id, Long noteId, ApplicationNoteRequest request);
    void deleteNote(Long id, Long noteId);
}
