package org.backend.application.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.application.dto.request.ApplicationFilterRequest;
import org.backend.application.dto.request.ApplicationNoteRequest;
import org.backend.application.dto.request.UpdateApplicationStatusRequest;
import org.backend.application.dto.response.ApplicationHistoryResponse;
import org.backend.application.dto.response.ApplicationNoteResponse;
import org.backend.application.dto.response.ApplicationOverviewResponse;
import org.backend.application.dto.response.ApplicationResponse;
import org.backend.application.entity.Application;
import org.backend.application.entity.ApplicationNote;
import org.backend.application.entity.ApplicationStatusHistory;
import org.backend.application.enums.ApplicationActorType;
import org.backend.application.enums.ApplicationHistoryAction;
import org.backend.application.enums.ApplicationStatus;
import org.backend.application.event.ApplicationEvent;
import org.backend.application.repository.ApplicationNoteRepository;
import org.backend.application.repository.ApplicationRepository;
import org.backend.application.repository.ApplicationStatusHistoryRepository;
import org.backend.application.service.EmployerApplicationService;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.resume.dto.response.ResumeVersionResponse;
import org.backend.resume.service.ResumeService;
import org.backend.user.entity.User;
import org.backend.user.service.UserService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class EmployerApplicationServiceImpl implements EmployerApplicationService {
    private static final String OTHER_REASON = "OTHER";

    private final ApplicationRepository applicationRepository;
    private final ApplicationStatusHistoryRepository historyRepository;
    private final ApplicationNoteRepository noteRepository;
    private final LookupValueRepository lookupValueRepository;
    private final ResumeService resumeService;
    private final UserService userService;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ApplicationResponse> search(ApplicationFilterRequest request) {
        ApplicationFilterRequest filter = request == null ? new ApplicationFilterRequest() : request;
        filter.setEmployerId(userService.getCurrentUserLogin().getId());
        return PageResponse.from(applicationRepository.findAll(filter.toSpecification(), filter.toPageable())
                .map(ApplicationResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    public ApplicationOverviewResponse overview(Long postId) {
        Map<ApplicationStatus, Long> byStatus = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus status : ApplicationStatus.values()) byStatus.put(status, 0L);
        applicationRepository.countByStatus(userService.getCurrentUserLogin().getId(), postId)
                .forEach(row -> byStatus.put((ApplicationStatus) row[0], (Long) row[1]));
        return ApplicationOverviewResponse.builder()
                .total(byStatus.values().stream().mapToLong(Long::longValue).sum())
                .byStatus(byStatus).build();
    }

    @Override
    @Transactional
    public ApplicationResponse get(Long id) {
        Application application = owned(id);
        if (application.getEmployerViewedAt() == null) {
            Instant now = Instant.now();
            application.setEmployerViewedAt(now);
            if (application.getStatus() == ApplicationStatus.APPLIED) {
                application.setStatus(ApplicationStatus.REVIEWING);
                application.setStatusChangedAt(now);
                historyRepository.save(ApplicationStatusHistory.builder()
                        .application(application).action(ApplicationHistoryAction.STATUS_CHANGED)
                        .fromStatus(ApplicationStatus.APPLIED).toStatus(ApplicationStatus.REVIEWING)
                        .actorType(ApplicationActorType.SYSTEM).build());
                eventPublisher.publishEvent(new ApplicationEvent(id, ApplicationHistoryAction.STATUS_CHANGED));
            }
            application = applicationRepository.saveAndFlush(application);
        }
        return detail(application);
    }

    @Override
    @Transactional(readOnly = true)
    public ResumeVersionResponse resume(Long id) {
        return resumeService.versionSnapshot(owned(id).getResumeVersionId());
    }

    @Override
    @Transactional
    public ApplicationResponse updateStatus(Long id, UpdateApplicationStatusRequest request) {
        User employer = userService.getCurrentUserLogin();
        Application application = owned(id);
        if (!Objects.equals(application.getVersion(), request.getVersion())) {
            throw new ConflictException(ErrorMessage.APPLICATION_MODIFIED);
        }
        ApplicationStatus from = application.getStatus();
        ApplicationStatus target = request.getToStatus();
        if (!from.employerTargets().contains(target)) {
            throw new BadRequestException(ErrorMessage.APPLICATION_INVALID_STATUS_TRANSITION, from, target);
        }
        String reasonCode = null;
        String note = null;
        if (target == ApplicationStatus.REJECTED) {
            reasonCode = request.getRejectionReasonCode() == null || request.getRejectionReasonCode().isBlank()
                    ? null : request.getRejectionReasonCode().trim().toUpperCase(Locale.ROOT);
            note = request.getRejectionNote() == null || request.getRejectionNote().isBlank()
                    ? null : request.getRejectionNote().trim();
            if (reasonCode == null) throw new BadRequestException(ErrorMessage.APPLICATION_REJECTION_REASON_REQUIRED);
            if (lookupValueRepository.findByTypeAndCodeInAndActiveTrue(
                    LookupTypes.APPLICATION_REJECTION_REASON, List.of(reasonCode)).isEmpty()) {
                throw new BadRequestException(ErrorMessage.APPLICATION_REJECTION_REASON_INVALID);
            }
            if (OTHER_REASON.equals(reasonCode) && note == null) {
                throw new BadRequestException(ErrorMessage.APPLICATION_REJECTION_NOTE_REQUIRED);
            }
            application.setRejectionReasonCode(reasonCode);
            application.setRejectionNote(note);
            application.setRejectionShared(request.isShareReasonWithCandidate());
        }
        Instant now = Instant.now();
        if (application.getEmployerViewedAt() == null) application.setEmployerViewedAt(now);
        application.setStatus(target);
        application.setStatusChangedAt(now);
        historyRepository.save(ApplicationStatusHistory.builder()
                .application(application).action(ApplicationHistoryAction.STATUS_CHANGED)
                .fromStatus(from).toStatus(target)
                .actorType(ApplicationActorType.EMPLOYER).actor(employer)
                .reasonCode(reasonCode).note(note).build());
        application = applicationRepository.saveAndFlush(application);
        eventPublisher.publishEvent(new ApplicationEvent(id, ApplicationHistoryAction.STATUS_CHANGED));

        Integer positions = application.getPost().getPositions();
        boolean filled = target == ApplicationStatus.HIRED && positions != null
                && applicationRepository.countByPost_IdAndStatus(application.getPost().getId(), ApplicationStatus.HIRED) >= positions;
        return detail(application).toBuilder().positionsFilled(filled).build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApplicationHistoryResponse> histories(Long id) {
        return historyRepository.findByApplication_IdOrderByCreatedAtAscIdAsc(owned(id).getId()).stream()
                .map(history -> ApplicationHistoryResponse.from(history, true, true)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApplicationNoteResponse> notes(Long id) {
        return noteRepository.findByApplication_IdOrderByCreatedAtDescIdDesc(owned(id).getId()).stream()
                .map(ApplicationNoteResponse::from).toList();
    }

    @Override
    @Transactional
    public ApplicationNoteResponse createNote(Long id, ApplicationNoteRequest request) {
        return ApplicationNoteResponse.from(noteRepository.save(ApplicationNote.builder()
                .application(owned(id)).author(userService.getCurrentUserLogin())
                .content(request.getContent().trim()).build()));
    }

    @Override
    @Transactional
    public ApplicationNoteResponse updateNote(Long id, Long noteId, ApplicationNoteRequest request) {
        ApplicationNote note = ownedNote(id, noteId);
        note.setContent(request.getContent().trim());
        return ApplicationNoteResponse.from(noteRepository.saveAndFlush(note));
    }

    @Override
    @Transactional
    public void deleteNote(Long id, Long noteId) {
        noteRepository.delete(ownedNote(id, noteId));
    }

    private ApplicationResponse detail(Application application) {
        return ApplicationResponse.from(application).toBuilder()
                .coverLetter(application.getCoverLetter())
                .rejectionReasonCode(application.getRejectionReasonCode())
                .rejectionNote(application.getRejectionNote())
                .rejectionShared(application.getStatus() == ApplicationStatus.REJECTED
                        ? application.isRejectionShared() : null)
                .withdrawReason(application.getWithdrawReason())
                .allowedNextStatuses(application.getStatus().employerTargets())
                .previousApplications(applicationRepository.findByPost_IdAndCandidate_IdAndIdNotOrderByCreatedAtDesc(
                                application.getPost().getId(), application.getCandidate().getId(), application.getId())
                        .stream().map(ApplicationResponse::from).toList())
                .histories(historyRepository.findByApplication_IdOrderByCreatedAtAscIdAsc(application.getId()).stream()
                        .map(history -> ApplicationHistoryResponse.from(history, true, true)).toList())
                .build();
    }

    private ApplicationNote ownedNote(Long id, Long noteId) {
        return noteRepository.findByIdAndApplication_IdAndAuthor_Id(noteId, owned(id).getId(),
                        userService.getCurrentUserLogin().getId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.APPLICATION_NOTE_NOT_FOUND));
    }

    private Application owned(Long id) {
        return applicationRepository.findByIdAndPost_Employer_Id(id, userService.getCurrentUserLogin().getId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.APPLICATION_NOT_FOUND));
    }
}
