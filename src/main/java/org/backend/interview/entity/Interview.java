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
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.address.entity.Address;
import org.backend.application.entity.Application;
import org.backend.application.enums.ApplicationActorType;
import org.backend.common.entity.SoftDeleteEntity;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.enums.InterviewType;
import org.backend.user.entity.User;
import org.hibernate.annotations.DynamicUpdate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Một buổi phỏng vấn của một đơn. Các cột do webhook / job ghi (vào phòng, thời lượng gọi, nhắc lịch) dùng
 * UPDATE trực tiếp không qua {@code @Version}; {@code @DynamicUpdate} để REST nghiệp vụ không ghi đè các cột đó.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@DynamicUpdate
@Table(name = "interviews")
public class Interview extends SoftDeleteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "application_id", nullable = false)
    private Application application;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "employer_id", nullable = false)
    private User employer;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "candidate_id", nullable = false)
    private User candidate;

    @Column(name = "round_no", nullable = false)
    private Integer roundNo;

    @Column(name = "round_title", length = 100)
    private String roundTitle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InterviewType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private InterviewStatus status;

    @Column(name = "scheduled_at", nullable = false)
    private Instant scheduledAt;

    @Column(name = "duration_minutes", nullable = false)
    private Integer durationMinutes;

    /** scheduled_at + duration_minutes, giữ sẵn để query trùng lịch / quá giờ không phải cộng interval. */
    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @OneToOne
    @JoinColumn(name = "address_id")
    private Address address;

    @Column(name = "contact_info")
    private String contactInfo;

    @Column(name = "note_for_candidate", columnDefinition = "TEXT")
    private String noteForCandidate;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "decline_reason", length = 500)
    private String declineReason;

    @Builder.Default
    @Column(name = "declined_after_confirm", nullable = false)
    private boolean declinedAfterConfirm = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancelled_by", length = 20)
    private ApplicationActorType cancelledBy;

    @Column(name = "cancel_reason", length = 500)
    private String cancelReason;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "reminder_sent_at")
    private Instant reminderSentAt;

    @Column(name = "videosdk_room_id", length = 100)
    private String videosdkRoomId;

    @Column(name = "room_closed_at")
    private Instant roomClosedAt;

    @Column(name = "employer_joined_at")
    private Instant employerJoinedAt;

    @Column(name = "candidate_joined_at")
    private Instant candidateJoinedAt;

    @Column(name = "call_started_at")
    private Instant callStartedAt;

    @Column(name = "call_ended_at")
    private Instant callEndedAt;

    @Builder.Default
    @Column(name = "call_duration_seconds", nullable = false)
    private long callDurationSeconds = 0;

    @Builder.Default
    @Column(name = "employer_attended_seconds", nullable = false)
    private long employerAttendedSeconds = 0;

    @Builder.Default
    @Column(name = "candidate_attended_seconds", nullable = false)
    private long candidateAttendedSeconds = 0;

    @Builder.Default
    @Column(name = "both_attended_seconds", nullable = false)
    private long bothAttendedSeconds = 0;

    @Column(name = "call_synced_at")
    private Instant callSyncedAt;

    @Version
    private Long version;

    @PrePersist
    @PreUpdate
    void syncEndsAt() {
        endsAt = getEndsAt();
    }

    public Instant getEndsAt() {
        return scheduledAt == null || durationMinutes == null ? endsAt
                : scheduledAt.plus(durationMinutes, ChronoUnit.MINUTES);
    }
}
