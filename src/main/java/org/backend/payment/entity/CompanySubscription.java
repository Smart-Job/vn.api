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
import org.backend.payment.enums.SubscriptionStatus;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

/**
 * Gói trả phí của một công ty. Quyền lợi là snapshot lúc mua nên admin sửa gói không ảnh hưởng gói đang chạy.
 * Gia hạn cùng gói kéo dài chính dòng này; nâng cấp tạo dòng mới và đánh dấu dòng cũ {@code REPLACED}.
 */
@Getter
@Setter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "company_subscriptions")
public class CompanySubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "plan_id", nullable = false)
    private Long planId;

    @Column(name = "plan_code", nullable = false, length = 30)
    private String planCode;

    @Column(name = "plan_name", nullable = false, length = 100)
    private String planName;

    @Column(name = "post_quota")
    private Integer postQuota;

    @Column(name = "featured_quota")
    private Integer featuredQuota;

    @Column(name = "featured_days", nullable = false)
    private Integer featuredDays;

    @Column(name = "interview_minutes")
    private Integer interviewMinutes;

    @Column(name = "post_visible_days", nullable = false)
    private Integer postVisibleDays;

    @Column(name = "listing_priority", nullable = false)
    private Integer listingPriority;

    @Column(name = "badge_label", length = 100)
    private String badgeLabel;

    @Column(nullable = false)
    private Integer months;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SubscriptionStatus status;

    /** Giá trị của gói (đã trừ giảm giá, chưa trừ bù trừ) — cơ sở tính phần còn lại khi nâng cấp. */
    @Builder.Default
    @Column(name = "amount_paid", nullable = false)
    private Long amountPaid = 0L;

    @Builder.Default
    @Column(name = "credit_applied", nullable = false)
    private Long creditApplied = 0L;

    @Column(name = "last_payment_order_id")
    private Long lastPaymentOrderId;

    @Column(name = "granted_by_user_id")
    private Long grantedByUserId;

    @Column(name = "replaced_by_id")
    private Long replacedById;

    @Column(length = 500)
    private String note;

    @Column(name = "expiring_notified_at")
    private Instant expiringNotifiedAt;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "last_modified_at", nullable = false)
    private Instant lastModifiedAt;
}
