package org.backend.agent.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.agent.llm.dto.ChatMessage;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class AgentChatRequest {

    @NotBlank(message = "AGENT_VALID_MESSAGE_REQUIRED")
    @Size(max = 2000, message = "AGENT_VALID_MESSAGE_MAX_2000")
    private String message;

    /** CV người dùng chọn đính kèm (lấy từ /api/v1/resumes/search); null nếu không đính kèm. */
    private Long resumeId;

    /**
     * revisionId của template người dùng vừa chọn sau action SELECT_RESUME_TEMPLATE, cần đăng nhập.
     * Có giá trị này thì lượt chat chỉ làm một việc: tạo CV từ thông tin trong đoạn chat.
     */
    private Long templateRevisionId;

    /**
     * Đoạn chat đang tiếp tục (conversationId của lần trả lời trước); BE tự lấy lịch sử từ DB, cần đăng nhập.
     * Để trống khi bắt đầu đoạn chat mới.
     */
    private Long conversationId;

    /** Chỉ dùng khi chưa đăng nhập (không lưu đoạn chat): các tin nhắn trước đó, cũ đến mới. */
    @Valid
    @Size(max = 50, message = "AGENT_VALID_HISTORY_MAX_50")
    private List<ChatMessage> history = new ArrayList<>();
}
