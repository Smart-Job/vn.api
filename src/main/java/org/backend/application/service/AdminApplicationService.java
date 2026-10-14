package org.backend.application.service;

import org.backend.application.dto.request.ApplicationFilterRequest;
import org.backend.application.dto.response.ApplicationHistoryResponse;
import org.backend.application.dto.response.ApplicationNoteResponse;
import org.backend.application.dto.response.ApplicationResponse;
import org.backend.common.response.PageResponse;
import org.backend.resume.dto.response.ResumeContentResponse;

import java.util.List;

public interface AdminApplicationService {
    PageResponse<ApplicationResponse> search(ApplicationFilterRequest request);
    ApplicationResponse get(Long id);
    ResumeContentResponse resume(Long id);
    List<ApplicationHistoryResponse> histories(Long id);
    List<ApplicationNoteResponse> notes(Long id);
}
