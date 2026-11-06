package org.backend.application.repository;

import org.backend.application.entity.ApplicationAiAssessment;
import org.backend.application.enums.ApplicationAiStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface ApplicationAiAssessmentRepository extends JpaRepository<ApplicationAiAssessment, Long> {
    List<ApplicationAiAssessment> findByApplicationIdIn(Collection<Long> applicationIds);

    @Modifying
    @Query("""
            update ApplicationAiAssessment a
            set a.requestId = :workerToken, a.startedAt = :startedAt,
                a.attemptCount = a.attemptCount + 1
            where a.applicationId = :applicationId and a.status = :pending
              and a.attemptCount < :maxAttempts
              and (a.startedAt is null or a.startedAt < :staleBefore)
            """)
    int claim(@Param("applicationId") Long applicationId, @Param("workerToken") String workerToken,
              @Param("startedAt") Instant startedAt, @Param("staleBefore") Instant staleBefore,
              @Param("maxAttempts") int maxAttempts, @Param("pending") ApplicationAiStatus pending);

    @Query("""
            select a.applicationId from ApplicationAiAssessment a
            where a.status = :pending and a.attemptCount < :maxAttempts
              and (a.startedAt is null or a.startedAt < :staleBefore)
            order by a.applicationId
            """)
    List<Long> findRecoverableIds(@Param("pending") ApplicationAiStatus pending,
                                  @Param("staleBefore") Instant staleBefore,
                                  @Param("maxAttempts") int maxAttempts, Pageable pageable);

    @Modifying
    @Query("""
            update ApplicationAiAssessment a set a.status = :failed
            where a.status = :pending and a.attemptCount >= :maxAttempts
              and (a.startedAt is null or a.startedAt < :staleBefore)
            """)
    int failExhausted(@Param("pending") ApplicationAiStatus pending,
                      @Param("failed") ApplicationAiStatus failed,
                      @Param("staleBefore") Instant staleBefore,
                      @Param("maxAttempts") int maxAttempts);

    @Modifying
    @Query("""
            update ApplicationAiAssessment a set a.status = :failed
            where a.applicationId = :applicationId and a.requestId = :workerToken
              and a.status = :pending
            """)
    int failClaimed(@Param("applicationId") Long applicationId, @Param("workerToken") String workerToken,
                    @Param("pending") ApplicationAiStatus pending, @Param("failed") ApplicationAiStatus failed);

    @Modifying
    @Query("""
            update ApplicationAiAssessment a set a.startedAt = null
            where a.applicationId = :applicationId and a.requestId = :workerToken
              and a.status = :pending and a.attemptCount < :maxAttempts
            """)
    int requeueClaimed(@Param("applicationId") Long applicationId, @Param("workerToken") String workerToken,
                       @Param("pending") ApplicationAiStatus pending, @Param("maxAttempts") int maxAttempts);

    @Modifying
    @Query("""
            update ApplicationAiAssessment a set a.status = :status, a.score = :score,
                a.note = :note, a.reviewsJson = :reviewsJson, a.scoredAt = :scoredAt
            where a.applicationId = :applicationId and a.resumeHash = :resumeHash
              and a.requestId = :requestId
              and a.status = :pending
            """)
    int finish(@Param("applicationId") Long applicationId, @Param("resumeHash") String resumeHash,
               @Param("requestId") String requestId,
               @Param("status") ApplicationAiStatus status, @Param("score") Integer score,
               @Param("note") String note, @Param("reviewsJson") String reviewsJson,
               @Param("scoredAt") Instant scoredAt,
               @Param("pending") ApplicationAiStatus pending);
}
