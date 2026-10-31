package org.backend.support.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.backend.support.model.SupportTypes.*;
import org.backend.user.enums.UserRole;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class SupportResponses {
    private SupportResponses() { }
    public record Capabilities(boolean canSend, boolean canClaim, boolean canRelease, boolean canAssign, boolean canResolve, boolean canReopen) { }
    public record PublicAssignee(String displayName) { }
    public record AdminAssignee(String id, String displayName, boolean available) { }
    public record AssigneeOption(String id, String displayName) { }
    public record RequesterIdentity(String id, String displayName, UserRole type, boolean available) { }
    public record ReadState(String lastReadMessageSeq, long unreadCount) { }
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record RequesterConversation(String id, String subject, Category category, Status status, long stateVersion,
        String lastMessageSeq, String lastEventSeq, Instant createdAt, Instant lastMessageAt, Instant lastActivityAt,
        Instant queueEnteredAt, Instant resolvedAt, ReadState readState, Capabilities capabilities, PublicAssignee assignedAdmin) { }
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record AdminConversation(String id, String subject, Category category, Status status, long stateVersion,
        String lastMessageSeq, String lastEventSeq, Instant createdAt, Instant lastMessageAt, Instant lastActivityAt,
        Instant queueEnteredAt, Instant resolvedAt, ReadState readState, Capabilities capabilities, AdminAssignee assignedAdmin,
        RequesterIdentity requester, boolean needsReassignment) { }
    public record Message(String id, String seq, String content, UserRole senderType, String senderDisplayName, boolean isMine, Instant createdAt) { }
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record RequesterEvent(String id, String seq, EventType type, UserRole actorType, String actorDisplayName,
        Status fromStatus, Status toStatus, String previousAssigneeDisplayName, String newAssigneeDisplayName,
        String reason, String resolutionSummary, long stateVersionAfter, String relatedMessageId, Instant createdAt) { }
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record AdminEvent(String id, String seq, EventType type, UserRole actorType, String actorDisplayName,
        Status fromStatus, Status toStatus, String previousAssigneeDisplayName, String newAssigneeDisplayName,
        String reason, String resolutionSummary, long stateVersionAfter, String relatedMessageId, Instant createdAt,
        String actorId, String previousAssigneeId, String newAssigneeId) { }
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record CursorPage<T>(List<T> items, String firstSeq, String lastSeq, boolean hasOlder, boolean hasNewer) { }
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record RequesterSnapshot(String id, Status status, long stateVersion, String lastMessageSeq, String lastEventSeq, PublicAssignee assignedAdmin) { }
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record AdminSnapshot(String id, Status status, long stateVersion, String lastMessageSeq, String lastEventSeq, AdminAssignee assignedAdmin) { }
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record CommandResult<S,E>(UUID commandId, boolean replayed, S conversation, Message message, E event) { }
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record RequesterSummary(String activeConversationId, long unreadConversationCount, long unreadMessageCount) { }
    public record AdminSummary(long openCount, long myInProgressCount, long needsReassignmentCount,
        long resolvedCount, long unreadConversationCount, long unreadMessageCount) { }
}
