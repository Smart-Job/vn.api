package org.backend.application.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.application.entity.Application;
import org.backend.application.entity.ApplicationStatusHistory;
import org.backend.application.enums.ApplicationActorType;
import org.backend.application.enums.ApplicationHistoryAction;
import org.backend.application.enums.ApplicationStatus;
import org.backend.application.event.ApplicationEvent;
import org.backend.application.repository.ApplicationRepository;
import org.backend.application.repository.ApplicationStatusHistoryRepository;
import org.backend.application.service.ApplicationStatusService;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.interview.repository.InterviewRepository;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.user.entity.User;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class ApplicationStatusServiceImpl implements ApplicationStatusService {
    private static final String OTHER_REASON = "OTHER";

    private final ApplicationRepository applicationRepository;
    private final ApplicationStatusHistoryRepository historyRepository;
    private final LookupValueRepository lookupValueRepository;
    private final InterviewRepository interviewRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional
    public Application change(Application application, ApplicationStatus target, ApplicationActorType actorType,
                              User actor, String reasonCode, String note, boolean shared, boolean publishEvent) {
        ApplicationStatus from = application.getStatus();
        String cleanNote = note == null || note.isBlank() ? null : note.trim();
        String cleanReason = null;
        if (target == ApplicationStatus.OFFER && interviewRepository.existsOpenByApplicationId(application.getId())) {
            throw new ConflictException(ErrorMessage.APPLICATION_HAS_OPEN_INTERVIEW);
        }
        if (target == ApplicationStatus.REJECTED) {
            cleanReason = reasonCode == null || reasonCode.isBlank() ? null : reasonCode.trim().toUpperCase(Locale.ROOT);
            if (cleanReason == null) throw new BadRequestException(ErrorMessage.APPLICATION_REJECTION_REASON_REQUIRED);
            if (lookupValueRepository.findForSelection(
                    LookupTypes.APPLICATION_REJECTION_REASON, List.of(cleanReason)).stream().noneMatch(org.backend.lookup.entity.LookupValue::isActive)) {
                throw new BadRequestException(ErrorMessage.APPLICATION_REJECTION_REASON_INVALID);
            }
            if (OTHER_REASON.equals(cleanReason) && cleanNote == null) {
                throw new BadRequestException(ErrorMessage.APPLICATION_REJECTION_NOTE_REQUIRED);
            }
            application.setRejectionReasonCode(cleanReason);
            application.setRejectionNote(cleanNote);
            application.setRejectionShared(shared);
        }
        Instant now = Instant.now();
        if (application.getEmployerViewedAt() == null) application.setEmployerViewedAt(now);
        application.setStatus(target);
        application.setStatusChangedAt(now);
        historyRepository.save(ApplicationStatusHistory.builder()
                .application(application).action(ApplicationHistoryAction.STATUS_CHANGED)
                .fromStatus(from).toStatus(target)
                .actorType(actorType).actor(actor)
                .reasonCode(cleanReason).note(cleanNote).build());
        Application saved = applicationRepository.saveAndFlush(application);
        if (publishEvent) {
            eventPublisher.publishEvent(new ApplicationEvent(saved.getId(), ApplicationHistoryAction.STATUS_CHANGED));
        }
        return saved;
    }
}
