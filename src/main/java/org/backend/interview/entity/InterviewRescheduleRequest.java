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
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.common.entity.AbstractAuditingEntity;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.enums.RescheduleRequestStatus;
import org.backend.user.entity.User;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "interview_reschedule_requests")
public class InterviewRescheduleRequest extends AbstractAuditingEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "interview_id", nullable = false)
    private Interview interview;

    @Builder.Default
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "proposed_times", nullable = false)
    private List<Instant> proposedTimes = new ArrayList<>();

    @Column(nullable = false, length = 500)
    private String reason;

    /** Trạng thái buổi lúc đề xuất, để khôi phục khi ứng viên rút đề xuất (IR-77). */
    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", nullable = false, length = 30)
    private InterviewStatus fromStatus;

    @Column(name = "original_scheduled_at", nullable = false)
    private Instant originalScheduledAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RescheduleRequestStatus status;

    @Column(name = "selected_time")
    private Instant selectedTime;

    @Column(name = "response_note", length = 500)
    private String responseNote;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "responded_by")
    private User respondedBy;

    @Column(name = "responded_at")
    private Instant respondedAt;
}
