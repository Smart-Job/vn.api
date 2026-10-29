package org.backend.post.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import org.backend.post.service.PostAdditionalSql;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.Subselect;
import org.hibernate.annotations.Synchronize;

/** Admin hold filtering before pagination; no submission or approval workflow is inferred. */
@Entity @Immutable @Subselect(PostAdditionalSql.PROJECTION)
@Synchronize({"employer_posts","employer_post_salaries","addresses","post_moderation_reviews"})
public class AdminPostHoldProjection {
    @Id private Long id;
    @Column(name="publication_held") private Boolean publicationHeld;
}
