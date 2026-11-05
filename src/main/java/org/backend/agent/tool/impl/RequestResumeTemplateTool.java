package org.backend.agent.tool.impl;

import lombok.RequiredArgsConstructor;
import org.backend.agent.dto.AgentAction;
import org.backend.agent.llm.dto.GenerateContentRequest.FunctionDeclaration;
import org.backend.agent.tool.AgentContext;
import org.backend.agent.tool.AgentTool;
import org.backend.common.exception.BadRequestException;
import org.backend.resume.service.ResumeService;
import org.backend.user.service.UserService;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Bước đầu của tạo CV qua chat: chưa tạo gì, chỉ báo FE mở danh sách template.
 * Chọn template là việc của người dùng trên FE, model không chọn thay.
 */
@Component
@RequiredArgsConstructor
public class RequestResumeTemplateTool implements AgentTool {

    public static final String NAME = "request_resume_template";

    private static final FunctionDeclaration DECLARATION = new FunctionDeclaration(NAME,
            "Show the template picker because the user wants a new CV built from details they describe in this chat. "
                    + "Call it once they have given some details about themselves. It creates nothing yet.",
            null);

    private final UserService userService;
    private final ResumeService resumeService;

    @Override
    public FunctionDeclaration declaration() {
        return DECLARATION;
    }

    @Override
    public boolean isAvailable(AgentContext context) {
        return !context.creatingResume();
    }

    @Override
    public Object execute(Map<String, Object> args, AgentContext context) {
        if (userService.findCurrentUserLogin().isEmpty()) {
            return stop(context, "Not started: creating a CV requires an account. Ask the user to log in first.");
        }
        try {
            resumeService.ensureCapacity();
        } catch (BadRequestException exception) {
            return stop(context, "Not started: the user already has the maximum number of CVs. "
                    + "Ask them to delete one first.");
        }
        context.action(AgentAction.selectResumeTemplate());
        return stop(context, "Template picker is being shown. Ask the user to choose a template; "
                + "the CV is created after they choose. No CV exists yet.");
    }

    private static Map<String, Object> stop(AgentContext context, String status) {
        context.resumeStatus(status);
        return Map.of("status", status);
    }
}
