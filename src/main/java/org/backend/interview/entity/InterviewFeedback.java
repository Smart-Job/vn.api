package org.backend.interview.entity;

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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.common.entity.AbstractAuditingEntity;
import org.backend.interview.enums.FeedbackNextStep;
import org.backend.interview.enums.InterviewResult;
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
@Table(name = "interview_feedbacks")
public class InterviewFeedback extends AbstractAuditingEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "interview_id", nullable = false, unique = true)
    private Interview interview;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "author_id", nullable = false)
    private User author;

    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(name = "technical_score", nullable = false)
    private Integer technicalScore;

    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(name = "communication_score", nullable = false)
    private Integer communicationScore;

    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(name = "english_score")
    private Integer englishScore;

    @Column(columnDefinition = "TEXT")
    private String comment;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private InterviewResult result;

    @Enumerated(EnumType.STRING)
    @Column(name = "next_step", nullable = false, length = 20)
    private FeedbackNextStep nextStep;

    @Builder.Default
    @Column(name = "share_result_with_candidate", nullable = false)
    private boolean shareResultWithCandidate = false;

    /** Khác null: kết quả đã đẩy đơn sang OFFER / REJECTED, khóa result và nextStep (IR-58). */
    @Column(name = "applied_to_application_at")
    private Instant appliedToApplicationAt;
}
