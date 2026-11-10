package org.backend.chat;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.backend.user.enums.UserRole;

/** Chat recruitment data is separate from AI conversations and Admin support. */
public final class ChatModels {
    private ChatModels() {}

    @Schema(name="RecruitmentChatOpenRequest")
    public record OpenRequest(Long applicationId) {}
    @Schema(name="RecruitmentChatSendRequest")
    public record SendRequest(UUID clientMessageId, String content) {}
    @Schema(name="RecruitmentChatReadRequest")
    public record ReadRequest(Long throughSequence) {}
    @Schema(name="RecruitmentChatMessage")
    public record Message(long id, long conversationId, long sequence, long senderId,
                          UUID clientMessageId, String content, Instant createdAt) {}
    @Schema(name="RecruitmentChatConversation")
    public record Conversation(long id, long companyId, String companyName, long sourceApplicationId,
            long peerId, String peerName, UserRole peerRole, Long peerAvatarFileId, boolean peerOnline,
            long lastSequence, long myReadSequence, long peerReadSequence, long unreadCount,
            Message lastMessage, Instant createdAt, Instant updatedAt) {}
    @Schema(name="RecruitmentChatInbox")
    public record Inbox(List<Conversation> items, int page, int size, long totalItems,
                        long unreadMessages, long unreadConversations) {}
    @Schema(name="RecruitmentChatMessagePage")
    public record MessagePage(List<Message> items, boolean hasMore, Long nextBeforeSequence, Long nextAfterSequence) {}
    @Schema(name="RecruitmentChatReadReceipt")
    public record ReadReceipt(long conversationId, long readerId, long throughSequence, long unreadCount) {}
    public record Event(List<Long> recipients, String type, Object data) {}
    public record SocketFrame(String type, Object data) {}
    public record Actor(long id, UserRole role) {}
    public record Participants(long employerId, long candidateId, long companyId, long applicationId) {
        public boolean contains(long id) { return employerId==id || candidateId==id; }
    }
    public record State(long id, long employerId, long candidateId, long companyId,
                        long lastSequence, long employerReadSequence, long candidateReadSequence) {
        public long peer(long actor) { return actor==employerId ? candidateId : employerId; }
        public long readSequence(long actor) { return actor==employerId ? employerReadSequence : candidateReadSequence; }
        public List<Long> users() { return List.of(employerId,candidateId); }
    }
}
