package org.backend.audit;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.Map;

@Entity
@Table(name = "admin_audit_events")
@Immutable
@Getter
@NoArgsConstructor
public class AdminAuditEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long actorId;
    private String action;
    private String targetType;
    private Long targetId;
    private String outcome;
    private Instant occurredAt;
    private String requestId;
    private String reason;
    @JdbcTypeCode(SqlTypes.JSON) @Column(columnDefinition = "jsonb")
    private Map<String, Object> beforeState;
    @JdbcTypeCode(SqlTypes.JSON) @Column(columnDefinition = "jsonb")
    private Map<String, Object> afterState;

    public AdminAuditEvent(Long actorId, String action, String targetType, Long targetId, String outcome,
                           String requestId, String reason, Map<String, Object> before, Map<String, Object> after) {
        this.actorId = actorId; this.action = action; this.targetType = targetType; this.targetId = targetId;
        this.outcome = outcome; this.requestId = requestId; this.reason = reason;
        this.beforeState = before; this.afterState = after; this.occurredAt = Instant.now();
    }
}
