package org.backend.post.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.backend.post.enums.PostModerationStatus;
import org.backend.user.entity.User;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.Map;

@Entity
@Table(name = "post_moderation_reviews")
@Immutable
@Getter
@NoArgsConstructor
public class PostModerationEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long postId;
    private Long actorId;
    private String action;
    private String source;
    @Enumerated(EnumType.STRING)
    private PostModerationStatus previousStatus;
    @Enumerated(EnumType.STRING)
    private PostModerationStatus newStatus;
    private long contentRevision;
    private long postVersion;
    private String reason;
    private Instant occurredAt;
    @JdbcTypeCode(SqlTypes.JSON) @Column(columnDefinition = "jsonb")
    private Map<String, Object> snapshot;

    public PostModerationEvent(EmployerPost post, User actor, String action, String source,
                               PostModerationStatus previous, PostModerationStatus target,
                               long revision, long version, String reason, Map<String, Object> snapshot) {
        this.postId = post.getId(); this.actorId = actor.getId(); this.action = action; this.source = source;
        this.previousStatus = previous; this.newStatus = target;
        this.contentRevision = revision; this.postVersion = version;
        this.reason = reason; this.snapshot = snapshot; this.occurredAt = Instant.now();
    }
}
