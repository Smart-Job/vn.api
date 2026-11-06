package org.backend.application.event;

import lombok.RequiredArgsConstructor;
import org.backend.application.entity.Application;
import org.backend.application.entity.ApplicationAiAssessment;
import org.backend.application.enums.ApplicationAiStatus;
import org.backend.application.enums.ApplicationHistoryAction;
import org.backend.application.repository.ApplicationAiAssessmentRepository;
import org.backend.application.repository.ApplicationRepository;
import org.backend.application.service.ApplicationAiScorer;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class ApplicationAiAssessmentListener {
    private final ApplicationRepository applicationRepository;
    private final ApplicationAiAssessmentRepository assessmentRepository;
    private final ApplicationAiScorer scorer;

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void queue(ApplicationEvent event) {
        if (!assessable(event)) return;
        Application application = applicationRepository.findById(event.applicationId()).orElse(null);
        if (application == null) return;
        ApplicationAiAssessment assessment = assessmentRepository.findById(application.getId())
                .orElseGet(() -> ApplicationAiAssessment.builder().applicationId(application.getId()).build());
        assessment.setResumeHash(ApplicationAiScorer.hash(application.getResumeSnapshot()));
        assessment.setRequestId(UUID.randomUUID().toString());
        assessment.setStatus(ApplicationAiStatus.PENDING);
        assessment.setScore(null);
        assessment.setNote(null);
        assessment.setReviewsJson(null);
        assessment.setScoredAt(null);
        assessment.setStartedAt(null);
        assessment.setAttemptCount(0);
        assessmentRepository.save(assessment);
    }

    @Async
    @TransactionalEventListener
    public void score(ApplicationEvent event) {
        if (assessable(event)) scorer.score(event.applicationId());
    }

    private static boolean assessable(ApplicationEvent event) {
        return event.action() == ApplicationHistoryAction.SUBMITTED
                || event.action() == ApplicationHistoryAction.RESUME_CHANGED;
    }
}
