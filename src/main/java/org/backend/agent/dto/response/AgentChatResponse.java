package org.backend.agent.dto.response;

import org.backend.home.dto.response.HomeJobResponse;

import java.util.List;

/**
 * reply: câu trả lời để hiển thị và lưu vào history. jobs: các việc đã dùng để trả lời, cùng dạng thẻ
 * với trang chủ (matchScore có khi tìm theo CV). resumeId: CV đã dùng, null nếu không đính kèm.
 */
public record AgentChatResponse(String reply, Long resumeId, List<HomeJobResponse> jobs) {
}
