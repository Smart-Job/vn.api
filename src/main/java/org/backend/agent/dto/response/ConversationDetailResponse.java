package org.backend.agent.dto.response;

import org.backend.agent.entity.Conversation;

import java.time.Instant;
import java.util.List;

/** Đoạn chat kèm toàn bộ tin nhắn, cũ đến mới. */
public record ConversationDetailResponse(Long id, String title, Instant lastMessageAt, Instant createdAt,
                                         List<ConversationMessageResponse> messages) {

    public static ConversationDetailResponse from(Conversation conversation, List<ConversationMessageResponse> messages) {
        return new ConversationDetailResponse(conversation.getId(), conversation.getTitle(),
                conversation.getLastMessageAt(), conversation.getCreatedAt(), messages);
    }
}
