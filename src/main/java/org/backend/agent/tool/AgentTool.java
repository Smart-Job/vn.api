package org.backend.agent.tool;

import org.backend.agent.llm.dto.GenerateContentRequest.FunctionDeclaration;

import java.util.Map;

/**
 * Một hàm model được phép gọi. Khai báo thành Spring bean là registry tự nhận.
 * execute chạy trong request của người dùng nên service bên dưới vẫn tự kiểm quyền như gọi qua API.
 */
public interface AgentTool {

    FunctionDeclaration declaration();

    /**
     * args là tham số model sinh ra theo schema trong declaration, phải kiểm tra lại trước khi dùng.
     * Kết quả được chuyển thành JSON gửi lại cho model.
     */
    Object execute(Map<String, Object> args, AgentContext context);

    /** Tool chỉ được khai báo cho model khi dùng được trong lượt chat này, vd cần CV đính kèm. */
    default boolean isAvailable(AgentContext context) {
        return true;
    }

    default String name() {
        return declaration().name();
    }
}
