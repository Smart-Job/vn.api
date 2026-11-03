package org.backend.application.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.application.entity.Application;
import org.backend.application.entity.ApplicationOffer;
import org.backend.application.entity.ApplicationStatusHistory;
import org.backend.application.enums.ApplicationActorType;
import org.backend.application.enums.ApplicationHistoryAction;
import org.backend.application.enums.ApplicationStatus;
import org.backend.application.enums.OfferStatus;
import org.backend.application.event.ApplicationEvent;
import org.backend.application.repository.ApplicationOfferRepository;
import org.backend.application.repository.ApplicationRepository;
import org.backend.application.repository.ApplicationStatusHistoryRepository;
import org.backend.application.service.ApplicationStatusService;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.interview.enums.InterviewResult;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.repository.InterviewFeedbackRepository;
import org.backend.interview.repository.InterviewRepository;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.user.entity.User;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ApplicationStatusServiceImpl implements ApplicationStatusService {
    private static final String OTHER_REASON = "OTHER";

    private final ApplicationRepository applicationRepository;
    private final ApplicationStatusHistoryRepository historyRepository;
    private final LookupValueRepository lookupValueRepository;
    private final InterviewRepository interviewRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final InterviewFeedbackRepository feedbackRepository;
    private final ApplicationOfferRepository offerRepository;

    @Override
    @Transactional
    public Application change(Application application, ApplicationStatus target, ApplicationActorType actorType,
                              User actor, String reasonCode, String note, boolean shared, boolean publishEvent) {
        ApplicationStatus from = application.getStatus();
        String cleanNote = note == null || note.isBlank() ? null : note.trim();
        String cleanReason = null;
        if (target == ApplicationStatus.OFFER) {
            if (interviewRepository.existsOpenByApplicationId(application.getId())) {
                throw new ConflictException(ErrorMessage.APPLICATION_HAS_OPEN_INTERVIEW);
            }
            if (!hasPassedInterview(application.getId())) {
                throw new BadRequestException(ErrorMessage.APPLICATION_OFFER_REQUIRES_PASSED_INTERVIEW);
            }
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
        if (from == ApplicationStatus.OFFER && target != ApplicationStatus.OFFER) {
            closePendingOffer(application, target, actorType, cleanNote);
        }
        Application saved = applicationRepository.saveAndFlush(application);
        if (publishEvent) {
            eventPublisher.publishEvent(new ApplicationEvent(saved.getId(), ApplicationHistoryAction.STATUS_CHANGED));
        }
        return saved;
    }

    @Override
    public boolean canOffer(Application application) {
        return !interviewRepository.existsOpenByApplicationId(application.getId()) && hasPassedInterview(application.getId());
    }

    @Override
    public Set<ApplicationStatus> employerTargets(Application application) {
        Set<ApplicationStatus> targets = EnumSet.noneOf(ApplicationStatus.class);
        targets.addAll(application.getStatus().employerTargets());
        if (targets.contains(ApplicationStatus.OFFER) && !canOffer(application)) targets.remove(ApplicationStatus.OFFER);
        return targets;
    }

    @Override
    public void closePendingOffer(Application application, ApplicationStatus target, ApplicationActorType actorType,
                                  String note) {
        ApplicationOffer offer = offerRepository.findByApplication_Id(application.getId())
                .filter(ApplicationOffer::isPending).orElse(null);
        if (offer == null) return;
        boolean declined = target == ApplicationStatus.REJECTED && actorType == ApplicationActorType.CANDIDATE;
        OfferStatus status = target == ApplicationStatus.HIRED ? OfferStatus.ACCEPTED
                : declined ? OfferStatus.DECLINED : OfferStatus.CANCELLED;
        offer.setStatus(status);
        if (status != OfferStatus.CANCELLED) offer.setRespondedAt(Instant.now());
        if (declined) offer.setDeclineReason(note);
        offerRepository.save(offer);
    }

    /** Buổi hoàn thành gần nhất có đánh giá PASS; buổi hủy / từ chối / vắng mặt không tính. */
    private boolean hasPassedInterview(Long applicationId) {
        return interviewRepository.findFirstByApplication_IdAndStatusOrderByCreatedAtDescIdDesc(
                        applicationId, InterviewStatus.COMPLETED)
                .flatMap(interview -> feedbackRepository.findByInterview_Id(interview.getId()))
                .map(feedback -> feedback.getResult() == InterviewResult.PASS)
                .orElse(false);
    }
}
