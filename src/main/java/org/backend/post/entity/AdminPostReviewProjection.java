package org.backend.post.entity;

import jakarta.persistence.*;
import org.backend.post.service.PostAdditionalSql;
import org.backend.post.enums.PostModerationStatus;
import org.hibernate.annotations.*;
import java.time.Instant;

/** SQL read model used only by Admin predicates, before counting and pagination. */
@Entity @Immutable @Subselect(PostAdditionalSql.PROJECTION)
@Synchronize({"employer_posts","employer_post_salaries","addresses","post_moderation_reviews"})
public class AdminPostReviewProjection {
    @Id private Long id;
    @Column(name="moderation_status") @Enumerated(EnumType.STRING) private PostModerationStatus moderationStatus;
    @Column(name="queue_time") private Instant queueTime;
}
