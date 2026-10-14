package org.backend.application.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.application.dto.request.ApplicationFilterRequest;
import org.backend.application.dto.response.ApplicationHistoryResponse;
import org.backend.application.dto.response.ApplicationNoteResponse;
import org.backend.application.dto.response.ApplicationResponse;
import org.backend.application.entity.Application;
import org.backend.application.enums.ApplicationStatus;
import org.backend.application.repository.ApplicationNoteRepository;
import org.backend.application.repository.ApplicationRepository;
import org.backend.application.repository.ApplicationStatusHistoryRepository;
import org.backend.application.service.AdminApplicationService;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.resume.dto.response.ResumeContentResponse;
import org.backend.resume.service.ResumeService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminApplicationServiceImpl implements AdminApplicationService {

    private final ApplicationRepository applicationRepository;
    private final ApplicationStatusHistoryRepository historyRepository;
    private final ApplicationNoteRepository noteRepository;
    private final ResumeService resumeService;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ApplicationResponse> search(ApplicationFilterRequest request) {
        ApplicationFilterRequest filter = request == null ? new ApplicationFilterRequest() : request;
        return PageResponse.from(applicationRepository.findAll(filter.toSpecification(), filter.toPageable())
                .map(ApplicationResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    public ApplicationResponse get(Long id) {
        return detail(application(id));
    }

    @Override
    @Transactional(readOnly = true)
    public ResumeContentResponse resume(Long id) {
        return resumeService.renderSnapshot(application(id).getResumeSnapshot());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApplicationHistoryResponse> histories(Long id) {
        return historiesFor(application(id).getId());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApplicationNoteResponse> notes(Long id) {
        return noteRepository.findByApplication_IdOrderByCreatedAtDescIdDesc(application(id).getId()).stream()
                .map(ApplicationNoteResponse::from)
                .toList();
    }

    private ApplicationResponse detail(Application application) {
        return ApplicationResponse.from(application).toBuilder()
                .coverLetter(application.getCoverLetter())
                .rejectionReasonCode(application.getRejectionReasonCode())
                .rejectionNote(application.getRejectionNote())
                .rejectionShared(application.getStatus() == ApplicationStatus.REJECTED ? application.isRejectionShared() : null)
                .withdrawReason(application.getWithdrawReason())
                .histories(historiesFor(application.getId()))
                .build();
    }

    private List<ApplicationHistoryResponse> historiesFor(Long applicationId) {
        return historyRepository.findByApplication_IdOrderByCreatedAtAscIdAsc(applicationId).stream()
                .map(history -> ApplicationHistoryResponse.from(history, true, true))
                .toList();
    }

    private Application application(Long id) {
        return applicationRepository.findWithPostById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.APPLICATION_NOT_FOUND));
    }
}
