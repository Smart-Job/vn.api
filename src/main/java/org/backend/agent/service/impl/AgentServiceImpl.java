package org.backend.agent.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.agent.config.AgentProperties;
import org.backend.agent.dto.AgentJobSummary;
import org.backend.agent.dto.AgentResumeSummary;
import org.backend.agent.dto.request.AgentChatRequest;
import org.backend.agent.dto.response.AgentChatResponse;
import org.backend.agent.llm.LlmClient;
import org.backend.agent.llm.LlmException;
import org.backend.agent.llm.dto.ChatMessage;
import org.backend.agent.llm.dto.ChatTextRequest;
import org.backend.agent.llm.dto.GenerateContentRequest;
import org.backend.agent.llm.dto.GenerateContentRequest.FunctionCallingMode;
import org.backend.agent.llm.dto.GenerateContentRequest.FunctionDeclaration;
import org.backend.agent.llm.dto.GenerateContentRequest.GenerationConfig;
import org.backend.agent.llm.dto.GenerateContentRequest.ThinkingConfig;
import org.backend.agent.llm.dto.GenerateContentRequest.Tool;
import org.backend.agent.llm.dto.GenerateContentRequest.ToolConfig;
import org.backend.agent.llm.dto.LlmContent;
import org.backend.agent.llm.dto.LlmContent.FunctionCall;
import org.backend.agent.llm.dto.LlmContent.FunctionResponse;
import org.backend.agent.event.ConversationExchangedEvent;
import org.backend.agent.service.AgentService;
import org.backend.agent.service.ConversationService;
import org.backend.agent.tool.AgentContext;
import org.backend.agent.tool.AgentTool;
import org.backend.agent.tool.AgentToolRegistry;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.exception.ServiceUnavailableException;
import org.backend.home.service.CandidateProfileResolver;
import org.backend.resume.entity.Resume;
import org.backend.resume.repository.ResumeRepository;
import org.backend.resume.service.ResumeService;
import org.backend.user.service.UserService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Hai bước: (1) llm/generate với function calling để chọn và chạy tool tìm việc,
 * (2) viết câu trả lời chỉ từ các việc tool tìm được: llm/generate với model nhẹ (app.agent.answer-model),
 * hoặc chat/text khi không đặt model đó.
 * Không @Transactional: một lượt chat gồm nhiều lần gọi LLM, không giữ kết nối DB suốt thời gian đó.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentServiceImpl implements AgentService {

    private final LlmClient llmClient;
    private final AgentToolRegistry toolRegistry;
    private final AgentProperties properties;
    private final ObjectMapper objectMapper;
    private final ResumeRepository resumeRepository;
    private final ResumeService resumeService;
    private final CandidateProfileResolver candidateProfileResolver;
    private final UserService userService;
    private final ConversationService conversationService;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Có conversationId: lịch sử lấy từ DB. Không có: người đã đăng nhập được tạo đoạn chat mới sau khi trả lời
     * thành công (lỗi LLM không để lại đoạn chat rỗng); khách dùng history FE gửi và không lưu gì.
     * Tin nhắn được lưu qua sự kiện bất đồng bộ nên không làm chậm câu trả lời.
     */
    @Override
    public AgentChatResponse chat(AgentChatRequest request) {
        Long conversationId = request.getConversationId();
        List<ChatMessage> history = conversationId == null
                ? recentHistory(request.getHistory())
                : conversationService.recentHistory(conversationId, properties.getMaxHistoryMessages());
        AgentResumeSummary resume = attachedResume(request.getResumeId());
        if (request.getTemplateRevisionId() != null) {
            resumeService.ensureCanCreate(request.getTemplateRevisionId());
        }
        AgentContext context = new AgentContext(resume, request.getTemplateRevisionId());
        String reply;
        try {
            runTools(request.getMessage(), history, context);
            if (context.creatingResume() && context.resumeStatus() == null) {
                context.resumeStatus("Not created: the CV could not be built. Ask the user to try again.");
            }
            reply = answer(request.getMessage(), history, context);
        } catch (LlmException exception) {
            log.warn("Agent chat failed: {}", exception.getMessage());
            throw new ServiceUnavailableException(ErrorMessage.AGENT_UNAVAILABLE);
        }
        Instant answeredAt = Instant.now();
        if (conversationId == null) {
            conversationId = userService.findCurrentUserLogin()
                    .map(user -> conversationService.start(user, request.getMessage(), answeredAt))
                    .orElse(null);
        }
        if (conversationId != null) {
            eventPublisher.publishEvent(new ConversationExchangedEvent(conversationId, request.getMessage(),
                    request.getResumeId(), reply, context.jobs(), answeredAt));
        }
        return new AgentChatResponse(reply, conversationId, request.getResumeId(), context.jobs(), context.action());
    }

    /**
     * API công khai nhưng đính kèm CV thì phải đăng nhập: không có token thì getCurrentUserLogin trả 401.
     * CV phải của người đang đăng nhập; kiểm tra trước để trả 404 thay vì để model tự xử lý lỗi.
     */
    private AgentResumeSummary attachedResume(Long resumeId) {
        if (resumeId == null) {
            return null;
        }
        Resume resume = resumeRepository.findByIdAndUser_Id(resumeId, userService.getCurrentUserLogin().getId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.RESUME_NOT_FOUND));
        return AgentResumeSummary.from(candidateProfileResolver.resolve(resume));
    }

    /**
     * Gọi model đến khi nó không gọi hàm nữa, hết maxSteps, hoặc đã có việc để trả lời: bước 2 viết câu trả lời,
     * không cần thêm một lượt model chỉ để tóm tắt.
     */
    private void runTools(String message, List<ChatMessage> history, AgentContext context) {
        List<FunctionDeclaration> declarations = toolRegistry.declarations(context);
        if (declarations.isEmpty()) {
            return;
        }
        List<LlmContent> contents = new ArrayList<>(history.stream().map(ChatMessage::toLlmContent).toList());
        contents.add(LlmContent.userText(toolPrompt(message, context)));
        for (int step = 0; step < properties.getMaxSteps(); step++) {
            LlmContent reply = llmClient.generate(toolRequest(contents, declarations, context)).firstCandidate().content();
            List<FunctionCall> calls = reply.functionCalls();
            if (calls.isEmpty()) {
                return;
            }
            context.markToolsCalled();
            // Gửi lại nguyên lượt model (kèm thoughtSignature), không dựng lại từ functionCall.
            contents.add(reply);
            contents.add(LlmContent.functionResponses(calls.stream().map(call -> execute(call, context)).toList()));
            if (context.hasJobs() || context.resumeStatus() != null) {
                return;
            }
        }
    }

    /**
     * Bước 2: có answerModel thì gọi llm/generate với model đó (nhanh hơn chat/text nhiều), không có thì dùng
     * chat/text như trước. Cùng system prompt, prompt và lịch sử ở cả hai đường.
     */
    private String answer(String message, List<ChatMessage> history, AgentContext context) {
        String prompt = answerPrompt(message, context);
        String model = properties.getAnswerModel();
        if (!StringUtils.hasText(model)) {
            return llmClient.chatText(new ChatTextRequest(prompt, properties.getAnswerSystemPrompt(),
                    properties.getAnswerMaxTokens(), history));
        }
        List<LlmContent> contents = new ArrayList<>(history.stream().map(ChatMessage::toLlmContent).toList());
        contents.add(LlmContent.userText(prompt));
        GenerateContentRequest request = GenerateContentRequest.builder()
                .model(model.trim())
                .systemInstruction(LlmContent.systemText(properties.getAnswerSystemPrompt()))
                .contents(contents)
                .generationConfig(GenerationConfig.builder().maxOutputTokens(properties.getAnswerMaxTokens()).build())
                .build();
        String text = llmClient.generate(request).firstCandidate().content().text();
        if (!StringUtils.hasText(text)) {
            throw new LlmException("LLM answer is empty");
        }
        return text.trim();
    }

    /** Người dùng đã chọn template thì bắt buộc gọi hàm: để AUTO model có thể chỉ đáp "đã nhận" mà không tạo CV. */
    private GenerateContentRequest toolRequest(List<LlmContent> contents, List<FunctionDeclaration> declarations,
                                               AgentContext context) {
        GenerateContentRequest.GenerateContentRequestBuilder builder = GenerateContentRequest.builder()
                .systemInstruction(LlmContent.systemText(properties.getToolSystemInstruction()))
                .contents(List.copyOf(contents))
                .tools(List.of(new Tool(declarations)))
                .toolConfig(ToolConfig.of(context.creatingResume() ? FunctionCallingMode.ANY : FunctionCallingMode.AUTO));
        if (StringUtils.hasText(properties.getThinkingLevel())) {
            builder.generationConfig(GenerationConfig.builder()
                    .thinkingConfig(new ThinkingConfig(properties.getThinkingLevel(), null)).build());
        }
        return builder.build();
    }

    /** Lỗi của hàm được trả cho model dưới dạng {"error": ...} để nó thử cách khác. */
    private FunctionResponse execute(FunctionCall call, AgentContext context) {
        AgentTool tool = toolRegistry.find(call.name(), context).orElse(null);
        if (tool == null) {
            return new FunctionResponse(call.id(), call.name(), Map.of("error", "Unknown function: " + call.name()));
        }
        try {
            Object result = tool.execute(call.args() == null ? Map.of() : call.args(), context);
            return new FunctionResponse(call.id(), call.name(), toResponse(result));
        } catch (RuntimeException exception) {
            log.warn("Agent tool {} failed: {}", call.name(), exception.getMessage());
            String error = exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
            return new FunctionResponse(call.id(), call.name(), Map.of("error", error));
        }
    }

    /** functionResponse.response phải là object JSON; list hay giá trị đơn được bọc vào "result". */
    @SuppressWarnings("unchecked")
    private Map<String, Object> toResponse(Object result) {
        Object json = objectMapper.convertValue(result, Object.class);
        if (json instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        return json == null ? Map.of() : Map.of("result", json);
    }

    private String toolPrompt(String message, AgentContext context) {
        if (context.resume() == null) {
            return message;
        }
        return message + "\n\n[Attached CV]\n" + json(context.resume());
    }

    private String answerPrompt(String message, AgentContext context) {
        StringBuilder prompt = new StringBuilder("User question:\n").append(message);
        if (context.resume() != null) {
            prompt.append("\n\nAttached CV:\n").append(json(context.resume()));
        }
        if (context.toolsCalled()) {
            prompt.append("\n\nJob search results (JSON):\n")
                    .append(json(context.jobs().stream().map(AgentJobSummary::from).toList()));
        } else {
            // Không gửi "[]": model nhẹ đọc là "không tìm thấy việc" kể cả khi người dùng chỉ chào.
            prompt.append("\n\nNo job search was run for this message: answer it directly, do not say that no jobs "
                    + "were found, and offer to search jobs if it fits.");
        }
        if (context.resumeStatus() != null) {
            prompt.append("\n\nCV creation status:\n").append(context.resumeStatus());
        }
        return prompt.toString();
    }

    private List<ChatMessage> recentHistory(List<ChatMessage> history) {
        if (history == null || history.isEmpty()) {
            return List.of();
        }
        int from = Math.max(0, history.size() - properties.getMaxHistoryMessages());
        return List.copyOf(history.subList(from, history.size()));
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot serialize agent prompt data", exception);
        }
    }
}
