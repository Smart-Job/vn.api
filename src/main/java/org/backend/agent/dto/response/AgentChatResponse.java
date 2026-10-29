package org.backend.agent.dto.response;

import org.backend.home.dto.response.HomeJobResponse;

import java.util.List;

/**
 * reply: câu trả lời. conversationId: đoạn chat chứa lượt này, gửi lại ở câu hỏi tiếp theo; null khi chưa đăng nhập.
 * jobs: tối đa 10 việc đã dùng để trả lời, cùng dạng thẻ với trang chủ (matchScore có khi tìm theo CV).
 * resumeId: CV đã dùng, null nếu không đính kèm.
 */
public record AgentChatResponse(String reply, Long conversationId, Long resumeId, List<HomeJobResponse> jobs) {
}
