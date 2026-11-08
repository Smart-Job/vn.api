package org.backend.post.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "post_recruitment_rounds", uniqueConstraints =
        @UniqueConstraint(name = "uk_post_recruitment_round", columnNames = {"post_id", "round_number"}))
public class RecruitmentRound {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** EAGER: EmployerPost has @SoftDelete, so Hibernate refuses a LAZY to-one here and the app fails to start. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "post_id", nullable = false)
    private EmployerPost post;

    @Column(name = "round_number", nullable = false)
    private Integer number;

    /** Unknown for historical posts imported by the migration. */
    @Column(name = "opened_at")
    private Instant openedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "close_reason", length = 20)
    private String closeReason;

    @Column(name = "positions", nullable = false)
    private Integer positions;

    @Column(name = "legacy", nullable = false)
    private boolean legacy;
}
