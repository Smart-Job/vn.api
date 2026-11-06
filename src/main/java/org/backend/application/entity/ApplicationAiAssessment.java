package org.backend.application.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.application.enums.ApplicationAiStatus;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "application_ai_assessments")
public class ApplicationAiAssessment {
    @Id
    @Column(name = "application_id")
    private Long applicationId;

    @Column(name = "resume_hash", nullable = false, length = 64)
    private String resumeHash;

    @Column(name = "request_id", nullable = false, length = 36)
    private String requestId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApplicationAiStatus status;

    private Integer score;

    @Column(columnDefinition = "TEXT")
    private String note;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "reviews_json", columnDefinition = "jsonb")
    private String reviewsJson;

    @Column(name = "scored_at")
    private Instant scoredAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Builder.Default
    @Column(name = "attempt_count", nullable = false)
    private int attemptCount = 0;
}
