package org.backend.agent.service;

import org.backend.agent.dto.request.ConversationFilterRequest;
import org.backend.agent.dto.response.ConversationDetailResponse;
import org.backend.agent.dto.response.ConversationResponse;
import org.backend.agent.llm.dto.ChatMessage;
import org.backend.common.response.PageResponse;
import org.backend.user.entity.User;

import java.time.Instant;
import java.util.List;

public interface ConversationService {

    /** Đoạn chat của người đang đăng nhập, mới hoạt động trước. */
    PageResponse<ConversationResponse> search(ConversationFilterRequest request);

    /** Đoạn chat hoạt động gần nhất; null nếu chưa có. */
    ConversationDetailResponse latest();

    ConversationDetailResponse get(Long id);

    /** Tạo đoạn chat mới, tiêu đề lấy từ câu hỏi đầu. */
    Long start(User user, String firstMessage, Instant at);

    /**
     * Tối đa {@code limit} tin gần nhất (cũ đến mới) để gửi lại cho model. Đoạn chat phải của người đang đăng nhập:
     * chưa đăng nhập thì 401, không phải của mình thì 404.
     */
    List<ChatMessage> recentHistory(Long conversationId, int limit);
}
