package org.backend.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDate;

/** Số đếm theo ngày (giờ Việt Nam) của một tin: hiển thị ở khối nổi bật, lượt xem chi tiết. Chỉ tăng bằng upsert. */
@Getter
@NoArgsConstructor
@Entity
@IdClass(PostDailyStat.Key.class)
@Table(name = "post_daily_stats")
public class PostDailyStat {

    @Id
    @Column(name = "post_id")
    private Long postId;

    @Id
    @Column(name = "stat_date")
    private LocalDate statDate;

    @Column(name = "featured_impressions", nullable = false)
    private long featuredImpressions;

    @Column(name = "detail_views", nullable = false)
    private long detailViews;

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class Key implements Serializable {
        private Long postId;
        private LocalDate statDate;
    }
}
