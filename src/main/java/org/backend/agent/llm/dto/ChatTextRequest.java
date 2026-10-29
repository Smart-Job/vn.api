package org.backend.agent.llm.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.util.List;

/** Body của wrapper chat/text: user_prompt, system_prompt, max_token, chat_history. */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record ChatTextRequest(String userPrompt, String systemPrompt, Integer maxToken, List<ChatMessage> chatHistory) {
}
