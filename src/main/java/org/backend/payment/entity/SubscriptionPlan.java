package org.backend.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
import org.backend.common.entity.SoftDeleteEntity;

/** Gói dịch vụ của công ty (Miễn phí / VIP / Siêu VIP). Hạn mức {@code null} = không giới hạn. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "subscription_plans")
public class SubscriptionPlan extends SoftDeleteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "monthly_price", nullable = false)
    private Long monthlyPrice;

    /** Lượt đăng tin mới mỗi chu kỳ. */
    @Column(name = "post_quota")
    private Integer postQuota;

    /** Lượt đẩy nổi bật mỗi chu kỳ. */
    @Column(name = "featured_quota")
    private Integer featuredQuota;

    @Builder.Default
    @Column(name = "featured_days", nullable = false)
    private Integer featuredDays = 7;

    /** Phút phỏng vấn online mỗi chu kỳ. */
    @Column(name = "interview_minutes")
    private Integer interviewMinutes;

    /** Mỗi tin đăng hiển thị bao nhiêu ngày. */
    @Column(name = "post_visible_days", nullable = false)
    private Integer postVisibleDays;

    /** Thứ tự ưu tiên trong tìm kiếm (Miễn phí 0, VIP 1, Siêu VIP 2); cũng dùng để so gói cao / thấp. */
    @Builder.Default
    @Column(name = "listing_priority", nullable = false)
    private Integer listingPriority = 0;

    @Column(name = "badge_label", length = 100)
    private String badgeLabel;

    @Builder.Default
    @Column(name = "is_free", nullable = false)
    private boolean free = false;

    @Builder.Default
    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;

    @Version
    private Long version;
}
