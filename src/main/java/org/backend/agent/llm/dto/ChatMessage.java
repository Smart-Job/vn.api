package org.backend.agent.llm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Một tin nhắn trong lịch sử chat/text; FE lưu và gửi lại nguyên dạng này. */
public record ChatMessage(
        @NotBlank(message = "AGENT_VALID_HISTORY_ROLE_INVALID")
        @Pattern(regexp = ROLE_USER + "|" + ROLE_ASSISTANT, message = "AGENT_VALID_HISTORY_ROLE_INVALID")
        String role,
        @NotBlank(message = "AGENT_VALID_HISTORY_CONTENT_REQUIRED")
        @Size(max = 4000, message = "AGENT_VALID_HISTORY_CONTENT_MAX_4000")
        String content) {

    public static final String ROLE_USER = "user";
    public static final String ROLE_ASSISTANT = "assistant";

    public LlmContent toLlmContent() {
        return new LlmContent(ROLE_ASSISTANT.equals(role) ? LlmContent.ROLE_MODEL : LlmContent.ROLE_USER,
                List.of(LlmContent.Part.text(content)));
    }
}
