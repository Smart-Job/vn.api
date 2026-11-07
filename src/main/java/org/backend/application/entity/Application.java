package org.backend.application.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.application.enums.ApplicationResumeSource;
import org.backend.application.enums.ApplicationStatus;
import org.backend.common.entity.SoftDeleteEntity;
import org.backend.post.entity.EmployerPost;
import org.backend.user.entity.User;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "applications")
public class Application extends SoftDeleteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "post_id", nullable = false)
    private EmployerPost post;

    @Column(name = "recruitment_round", nullable = false)
    private Integer recruitmentRound;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "candidate_id", nullable = false)
    private User candidate;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "resume_source", nullable = false, length = 20)
    private ApplicationResumeSource resumeSource = ApplicationResumeSource.BUILDER;

    @Column(name = "resume_id", nullable = false)
    private Long resumeId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "resume_snapshot", nullable = false)
    private String resumeSnapshot;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(nullable = false, length = 100)
    private String email;

    @Column(nullable = false, length = 20)
    private String phone;

    @Column(name = "cover_letter", columnDefinition = "TEXT")
    private String coverLetter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ApplicationStatus status;

    @Column(name = "status_changed_at", nullable = false)
    private Instant statusChangedAt;

    @Column(name = "employer_viewed_at")
    private Instant employerViewedAt;

    @Column(name = "rejection_reason_code", length = 50)
    private String rejectionReasonCode;

    @Column(name = "rejection_note", columnDefinition = "TEXT")
    private String rejectionNote;

    @Builder.Default
    @Column(name = "rejection_shared", nullable = false)
    private boolean rejectionShared = false;

    @Column(name = "withdraw_reason", columnDefinition = "TEXT")
    private String withdrawReason;

    @Version
    private Long version;
}
