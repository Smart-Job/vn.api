package org.backend.agent.event;

import org.backend.home.dto.response.HomeJobResponse;

import java.time.Instant;
import java.util.List;

/** Một lượt hỏi đáp xong, cần lưu vào đoạn chat; phát sau khi đã có câu trả lời để không làm chậm API chat. */
public record ConversationExchangedEvent(Long conversationId, String question, Long resumeId, String reply,
                                         List<HomeJobResponse> jobs, Instant answeredAt) {
}
