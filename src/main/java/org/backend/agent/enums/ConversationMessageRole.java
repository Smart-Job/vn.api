package org.backend.agent.enums;

import org.backend.agent.llm.dto.ChatMessage;

/** Lưu dạng USER/ASSISTANT; trả cho FE và gửi cho chat/text dạng chữ thường như {@link ChatMessage}. */
public enum ConversationMessageRole {
    USER(ChatMessage.ROLE_USER),
    ASSISTANT(ChatMessage.ROLE_ASSISTANT);

    private final String chatRole;

    ConversationMessageRole(String chatRole) {
        this.chatRole = chatRole;
    }

    public String chatRole() {
        return chatRole;
    }
}
