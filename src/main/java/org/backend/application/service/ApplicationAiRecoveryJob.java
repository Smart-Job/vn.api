package org.backend.application.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.application.config.ApplicationAiProperties;
import org.backend.application.enums.ApplicationAiStatus;
import org.backend.application.repository.ApplicationAiAssessmentRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;

/** Restarts work lost between commit and async execution, including after an API restart. */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApplicationAiRecoveryJob {
    private final ApplicationAiAssessmentRepository repository;
    private final ApplicationAiScorer scorer;
    private final ApplicationAiProperties properties;
    private final PlatformTransactionManager transactionManager;

    @Scheduled(fixedDelayString = "${app.application.ai.recovery-interval:PT1M}")
    public void recover() {
        Instant staleBefore = Instant.now().minus(properties.getStaleAfter());
        List<Long> ids = new TransactionTemplate(transactionManager).execute(tx -> {
            int exhausted = repository.failExhausted(ApplicationAiStatus.PENDING, ApplicationAiStatus.FAILED,
                    staleBefore, properties.getMaxAttempts());
            if (exhausted > 0) log.warn("Marked {} stale application AI assessments as failed", exhausted);
            return repository.findRecoverableIds(ApplicationAiStatus.PENDING, staleBefore,
                    properties.getMaxAttempts(), PageRequest.of(0, 10));
        });
        if (ids == null || ids.isEmpty()) return;
        log.info("Recovering {} pending application AI assessments", ids.size());
        ids.forEach(scorer::scoreAsync);
    }
}
