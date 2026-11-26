package org.backend.post.event;

import lombok.extern.slf4j.Slf4j;
import org.backend.post.entity.AdminPostRiskAssessment;
import org.backend.post.enums.AdminPostRiskAssessmentStatus;
import org.backend.post.repository.AdminPostRiskAssessmentRepository;
import org.backend.post.service.AdminPostRiskReviewService;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;

@Slf4j
@Component
public class AdminPostRiskReviewListener {
    private final AdminPostRiskAssessmentRepository assessments;
    private final AdminPostRiskReviewService reviewer;

    public AdminPostRiskReviewListener(
            AdminPostRiskAssessmentRepository assessments,
            AdminPostRiskReviewService reviewer) {
        this.assessments = assessments;
        this.reviewer = reviewer;
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void queue(AdminPostRiskReviewRequestedEvent event) {
        var assessment = assessments.findById(event.postId())
                .orElseGet(() -> AdminPostRiskAssessment.builder().postId(event.postId()).build());
        assessment.setRequestId(event.requestId());
        assessment.setStatus(AdminPostRiskAssessmentStatus.PENDING);
        assessment.setResultJson(null);
        assessment.setUpdatedAt(Instant.now());
        assessments.save(assessment);
    }

    @Async
    @TransactionalEventListener
    public void analyze(AdminPostRiskReviewRequestedEvent event) {
        try {
            reviewer.analyzeAndSave(event.postId(), event.requestId());
        } catch (Exception exception) {
            log.error("Could not start automatic risk review for post {}", event.postId(), exception);
        }
    }
}
