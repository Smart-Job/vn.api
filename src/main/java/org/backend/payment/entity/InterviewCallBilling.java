package org.backend.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.payment.enums.CallBillingStatus;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

/**
 * Phút gọi của một buổi phỏng vấn ONLINE: phút đang giữ và kết quả quyết toán. Các số liệu quyết toán là cộng dồn,
 * nên buổi được dời lịch sau khi đã quyết toán có thể giữ phút lại và quyết toán tiếp phần chênh.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "interview_call_billings")
public class InterviewCallBilling {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "interview_id", nullable = false, unique = true)
    private Long interviewId;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private CallBillingStatus status;

    @Builder.Default
    @Column(name = "reserved_minutes", nullable = false)
    private Integer reservedMinutes = 0;

    @Builder.Default
    @Column(name = "billed_seconds", nullable = false)
    private Long billedSeconds = 0L;

    @Builder.Default
    @Column(name = "billed_minutes", nullable = false)
    private Integer billedMinutes = 0;

    @Builder.Default
    @Column(name = "charged_minutes", nullable = false)
    private Integer chargedMinutes = 0;

    @Builder.Default
    @Column(name = "shortfall_minutes", nullable = false)
    private Integer shortfallMinutes = 0;

    @Column(name = "settled_at")
    private Instant settledAt;

    @Builder.Default
    @Column(name = "settle_attempts", nullable = false)
    private Integer settleAttempts = 0;

    @Column(name = "last_error", length = 255)
    private String lastError;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "last_modified_at", nullable = false)
    private Instant lastModifiedAt;
}
