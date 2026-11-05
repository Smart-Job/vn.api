package org.backend.notification.inapp.entity;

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
import org.backend.common.entity.AbstractAuditingEntity;
import org.backend.notification.inapp.enums.NotificationTargetType;
import org.backend.notification.inapp.enums.NotificationType;

import java.time.Instant;

/**
 * Một thông báo trong hộp thư của người dùng. title/content là bản tiếng Việt; titleEn/contentEn
 * là bản tiếng Anh. Các dòng cũ chỉ có title/content và được trả về nguyên bản.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "notifications")
public class Notification extends AbstractAuditingEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Chỉ lưu id: User có @SoftDelete nên Hibernate không cho quan hệ LAZY. */
    @Column(name = "recipient_id", nullable = false)
    private Long recipientId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private NotificationType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 30)
    private NotificationTargetType targetType;

    @Column(name = "target_id")
    private Long targetId;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "title_en")
    private String titleEn;

    @Column(name = "content_en", columnDefinition = "TEXT")
    private String contentEn;

    /** Trang FE mở khi bấm vào thông báo, cùng đường dẫn với email. */
    @Column(length = 500)
    private String link;

    @Column(name = "read_at")
    private Instant readAt;
}
