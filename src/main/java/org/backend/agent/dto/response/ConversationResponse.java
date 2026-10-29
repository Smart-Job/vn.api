package org.backend.agent.dto.response;

import org.backend.agent.entity.Conversation;

import java.time.Instant;

/** Một dòng trong danh sách đoạn chat. */
public record ConversationResponse(Long id, String title, Instant lastMessageAt, Instant createdAt) {

    public static ConversationResponse from(Conversation conversation) {
        return new ConversationResponse(conversation.getId(), conversation.getTitle(),
                conversation.getLastMessageAt(), conversation.getCreatedAt());
    }
}
