package org.backend.agent.enums;

/** Việc FE cần làm thêm sau khi hiển thị câu trả lời. */
public enum AgentActionType {
    /** Mở danh sách template; người dùng chọn xong thì gửi lại /agent/chat kèm templateRevisionId. */
    SELECT_RESUME_TEMPLATE,
    /** CV đã được tạo: hiện nút mở CV theo resumeId. */
    RESUME_CREATED
}
