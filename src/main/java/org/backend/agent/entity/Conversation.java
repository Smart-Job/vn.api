package org.backend.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.common.entity.SoftDeleteEntity;

import java.time.Instant;

/** Một đoạn chat với trợ lý tìm việc; chỉ tạo cho người dùng đã đăng nhập. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "conversations")
public class Conversation extends SoftDeleteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Chỉ lưu id: User có @SoftDelete nên Hibernate không cho quan hệ LAZY, mà ở đây chỉ cần id. */
    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** Lấy từ câu hỏi đầu tiên. */
    @Column(nullable = false, length = 100)
    private String title;

    /** Sắp xếp danh sách đoạn chat; cập nhật khi lưu tin nhắn. */
    @Column(name = "last_message_at", nullable = false)
    private Instant lastMessageAt;
}
