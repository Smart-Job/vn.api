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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.application.enums.OfferStatus;
import org.backend.common.entity.AbstractAuditingEntity;

import java.time.Instant;
import java.time.LocalDate;

/** Đề nghị làm việc tối thiểu (đặc tả 9.5): mỗi đơn tối đa một đề nghị, NTD sửa / gửi lại khi còn {@code SENT}. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "application_offers")
public class ApplicationOffer extends AbstractAuditingEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "application_id", nullable = false, unique = true)
    private Application application;

    @Column(nullable = false, length = 200)
    private String position;

    /** Lương đề nghị, VND / tháng. */
    @Column(nullable = false)
    private Long salary;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(columnDefinition = "TEXT")
    private String note;

    /** Hạn ứng viên phản hồi; quá hạn thì không chấp nhận được nữa. */
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OfferStatus status;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;

    @Column(name = "responded_at")
    private Instant respondedAt;

    @Column(name = "decline_reason", columnDefinition = "TEXT")
    private String declineReason;

    @Version
    private Long version;

    public boolean isPending() {
        return status == OfferStatus.SENT;
    }

    public boolean isExpired(Instant now) {
        return isPending() && !expiresAt.isAfter(now);
    }
}
