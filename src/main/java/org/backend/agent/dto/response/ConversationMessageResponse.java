package org.backend.agent.dto.response;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;

/**
 * role: user/assistant. resumeId: CV đính kèm (tin của người dùng). jobs: các thẻ việc đã gợi ý (tin của trợ lý),
 * cùng dạng {@code jobs} của API chat; null nếu không có.
 */
public record ConversationMessageResponse(Long id, String role, String content, Long resumeId, JsonNode jobs,
                                          Instant createdAt) {
}
