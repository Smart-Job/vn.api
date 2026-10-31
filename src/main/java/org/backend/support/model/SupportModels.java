package org.backend.support.model;

import lombok.Data;
import org.backend.support.model.SupportTypes.*;
import org.backend.user.enums.UserRole;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** Plain SQL models, deliberately not JPA entities scanned by the shared persistence unit. */
public final class SupportModels {
    private SupportModels() { }
    public record Account(long id, String displayName, UserRole role, boolean active, boolean verified, boolean deleted, Set<String> permissions) {
        public boolean available() { return active && verified && !deleted; }
        public boolean requester() { return available() && (role == UserRole.EMPLOYER || role == UserRole.JOB_SEEKER); }
        public boolean assignee() { return available() && role == UserRole.ADMIN && permissions.containsAll(Set.of("support_read","support_reply")); }
        public boolean has(String permission) { return permissions.contains(permission); }
    }
    @Data
    public static class Conversation {
        private long id;
        private long requesterId;
        private UserRole requesterType;
        private String requesterDisplayName;
        private String subject;
        private Category category;
        private Status status;
        private Long assignedAdminId;
        private long stateVersion;
        private long lastMessageSeq;
        private long lastEventSeq;
        private Instant lastMessageAt;
        private Instant lastActivityAt;
        private Instant queueEnteredAt;
        private Instant resolvedAt;
        private Long resolvedBy;
        private Instant createdAt;
        private Instant updatedAt;
    }
    public record Message(long id, long conversationId, long seq, long senderId, UserRole senderType, String senderDisplayName, String content, Instant createdAt) { }
    public record Event(long id, long conversationId, long seq, EventType type, long actorId, UserRole actorType,
                        String actorDisplayName, Status fromStatus, Status toStatus, Long previousAssigneeId,
                        Long newAssigneeId, String previousAssigneeDisplayName, String newAssigneeDisplayName,
                        String reason, String resolutionSummary, long stateVersionAfter, Long relatedMessageId, Instant createdAt) { }
    public record ReadState(long lastReadMessageSeq, long unreadCount) { }
    public record Snapshot(long id, Status status, long stateVersion, long lastMessageSeq, long lastEventSeq,
                           Long assignedAdminId, String assignedAdminDisplayName, Boolean assignedAdminAvailable) { }
    public record Receipt(long actorId, UUID commandId, String operation, Long targetConversationId, String requestHash,
                          long resultConversationId, Long resultMessageId, Long resultEventId, Snapshot snapshot) { }
}
