package org.backend.agent.dto.response;

import org.backend.agent.dto.AgentAction;
import org.backend.home.dto.response.HomeJobResponse;

import java.util.List;

/**
 * reply: câu trả lời. conversationId: đoạn chat chứa lượt này, gửi lại ở câu hỏi tiếp theo; null khi chưa đăng nhập.
 * jobs: tối đa 10 việc đã dùng để trả lời, cùng dạng thẻ với trang chủ (matchScore có khi tìm theo CV).
 * resumeId: CV đã dùng, null nếu không đính kèm.
 * action: việc FE cần làm thêm (chọn template, mở CV vừa tạo); null nếu không có.
 */
public record AgentChatResponse(String reply, Long conversationId, Long resumeId, List<HomeJobResponse> jobs,
                                AgentAction action) {
}
