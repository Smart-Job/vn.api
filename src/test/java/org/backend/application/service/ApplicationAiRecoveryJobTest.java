package org.backend.application.service;

import org.backend.application.config.ApplicationAiProperties;
import org.backend.application.enums.ApplicationAiStatus;
import org.backend.application.repository.ApplicationAiAssessmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApplicationAiRecoveryJobTest {
    @Test
    void resubmitsPendingWorkAfterRestart() {
        var repository = mock(ApplicationAiAssessmentRepository.class);
        var scorer = mock(ApplicationAiScorer.class);
        var transactions = mock(PlatformTransactionManager.class);
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(repository.findRecoverableIds(eq(ApplicationAiStatus.PENDING), any(), eq(2), any(Pageable.class)))
                .thenReturn(List.of(413L));

        new ApplicationAiRecoveryJob(repository, scorer, new ApplicationAiProperties(), transactions).recover();

        verify(repository).failExhausted(eq(ApplicationAiStatus.PENDING), eq(ApplicationAiStatus.FAILED), any(), eq(2));
        verify(scorer).scoreAsync(413L);
    }
}
