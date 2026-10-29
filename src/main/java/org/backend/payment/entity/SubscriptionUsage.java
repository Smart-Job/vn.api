package org.backend.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.payment.enums.SubscriptionFeature;
import org.backend.payment.enums.UsageRefType;

import java.time.Instant;

/** Một lần dùng quyền lợi (append-only). Đã dùng trong chu kỳ = tổng {@code quantity} có {@code usedAt} trong chu kỳ. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "subscription_usages")
public class SubscriptionUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    /** null khi đang dùng gói Miễn phí. */
    @Column(name = "subscription_id")
    private Long subscriptionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SubscriptionFeature feature;

    @Column(nullable = false)
    private Integer quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "ref_type", length = 30)
    private UsageRefType refType;

    @Column(name = "ref_id")
    private Long refId;

    @Column(name = "used_at", nullable = false)
    private Instant usedAt;

    @Column(name = "created_by_user_id")
    private Long createdByUserId;
}
