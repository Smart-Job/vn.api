package org.backend.application.repository;

import org.backend.application.entity.ApplicationAiAssessment;
import org.backend.application.enums.ApplicationAiStatus;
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
