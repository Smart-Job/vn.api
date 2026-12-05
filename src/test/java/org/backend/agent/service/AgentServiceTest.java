package org.backend.agent.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.agent.config.AgentProperties;
import org.backend.agent.dto.request.AgentChatRequest;
import org.backend.agent.dto.response.AgentChatResponse;
import org.backend.agent.event.ConversationExchangedEvent;
import org.backend.agent.llm.LlmClient;
import org.backend.agent.llm.LlmException;
import org.backend.agent.llm.dto.ChatMessage;
import org.backend.agent.llm.dto.ChatTextRequest;
import org.backend.agent.llm.dto.GenerateContentRequest;
import org.backend.agent.llm.dto.GenerateContentRequest.FunctionDeclaration;
import org.backend.agent.llm.dto.GenerateContentResponse;
import org.backend.agent.llm.dto.LlmContent;
import org.backend.agent.llm.dto.LlmContent.FunctionCall;
import org.backend.agent.llm.dto.LlmContent.Part;
import org.backend.agent.service.impl.AgentServiceImpl;
import org.backend.agent.tool.AgentContext;
import org.backend.agent.tool.AgentTool;
import org.backend.agent.tool.AgentToolRegistry;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.exception.UnauthorizedException;
import org.backend.common.exception.ServiceUnavailableException;
import org.backend.home.dto.response.HomeJobResponse;
import org.backend.home.service.CandidateProfileResolver;
import org.backend.home.service.JobMatchScorer;
import org.backend.post.dto.response.EmployerPostResponse;
import org.backend.resume.entity.Resume;
import org.backend.resume.repository.ResumeRepository;
import org.backend.resume.service.ResumeService;
import org.backend.agent.dto.AgentAction;
import org.backend.agent.enums.AgentActionType;
import org.backend.agent.llm.dto.GenerateContentRequest.FunctionCallingMode;
import org.backend.user.entity.User;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.ApplicationEventPublisher;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentServiceTest {

    private final LlmClient llmClient = mock(LlmClient.class);
    private final ResumeRepository resumeRepository = mock(ResumeRepository.class);
    private final ResumeService resumeService = mock(ResumeService.class);
    private final CandidateProfileResolver profileResolver = mock(CandidateProfileResolver.class);
    private final UserService userService = mock(UserService.class);
    private final ConversationService conversationService = mock(ConversationService.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final AgentProperties properties = new AgentProperties();

    @BeforeEach
    void setUp() {
        when(userService.getCurrentUserLogin()).thenReturn(User.builder().id(7L).build());
        when(llmClient.chatText(any())).thenReturn("Có 1 việc phù hợp.");
        // Các test bên dưới kiểm tra đường chat/text (answerModel trống); đường llm/generate có test riêng.
        properties.setAnswerModel("");
    }

    @Test
    void answerModelWritesAnswerThroughGenerateWithHistoryAndKeepsToolStepOnDefaultModel() {
        properties.setAnswerModel("gemini-3.5-flash-lite");
        AgentService service = service(tool("search_jobs", (args, context) -> {
            context.addJobs(List.of(card(101L, "Java Backend")));
            return Map.of("total", 1);
        }));
        when(llmClient.generate(any())).thenReturn(
                call("c1", "search_jobs", Map.of("skills", List.of("Java")), "sig-1"), text("  Có 1 việc Java.  "));
        AgentChatRequest chat = request("Tìm việc Java", null);
        chat.setHistory(List.of(new ChatMessage("user", "trước"), new ChatMessage("assistant", "đáp")));

        AgentChatResponse response = service.chat(chat);

        assertEquals("Có 1 việc Java.", response.reply());
        verify(llmClient, never()).chatText(any());
        ArgumentCaptor<GenerateContentRequest> captor = ArgumentCaptor.forClass(GenerateContentRequest.class);
        verify(llmClient, times(2)).generate(captor.capture());
        GenerateContentRequest toolStep = captor.getAllValues().get(0);
        GenerateContentRequest answerStep = captor.getAllValues().get(1);
        assertEquals(null, toolStep.model());
        assertEquals("gemini-3.5-flash-lite", answerStep.model());
        assertEquals(null, answerStep.tools());
        assertEquals(properties.getAnswerSystemPrompt(), answerStep.systemInstruction().text());
        assertEquals(properties.getAnswerMaxTokens(), answerStep.generationConfig().maxOutputTokens());
        List<LlmContent> contents = answerStep.contents();
        assertEquals(List.of("user", "model", "user"), contents.stream().map(LlmContent::role).toList());
        assertTrue(contents.get(2).text().contains("\"title\":\"Java Backend\""));
    }

    @Test
    void emptyGeneratedAnswerBecomesServiceUnavailable() {
        properties.setAnswerModel("gemini-3.5-flash-lite");
        AgentService service = service(tool("search_jobs", (args, context) -> Map.of()));
        when(llmClient.generate(any())).thenReturn(text("ok"), text("   "));

        assertThrows(org.backend.common.exception.ServiceUnavailableException.class,
                () -> service.chat(request("Xin chào", null)));
    }

    @Test
    void runsToolThenWritesAnswerFromFoundJobs() {
        AgentService service = service(tool("search_jobs", (args, context) -> {
            context.addJobs(List.of(card(101L, "Java Backend")));
            return Map.of("total", 1);
        }));
        when(llmClient.generate(any())).thenReturn(call("c1", "search_jobs", Map.of("skills", List.of("Java")), "sig-1"));

        AgentChatResponse response = service.chat(request("Tìm việc Java", null));

        assertEquals("Có 1 việc phù hợp.", response.reply());
        assertEquals(List.of(101L), response.jobs().stream().map(job -> job.job().getId()).toList());
        // Đã có việc thì không cần thêm lượt model nào trước khi viết câu trả lời.
        verify(llmClient, times(1)).generate(any());
        ChatTextRequest answer = captureAnswer();
        assertTrue(answer.userPrompt().contains("Tìm việc Java"));
        assertTrue(answer.userPrompt().contains("\"title\":\"Java Backend\""));
        assertEquals(properties.getAnswerSystemPrompt(), answer.systemPrompt());
    }

    @Test
    void retriesWhenFirstSearchFindsNothingAndKeepsThoughtSignature() {
        List<Integer> calls = new ArrayList<>();
        AgentService service = service(tool("search_jobs", (args, context) -> {
            calls.add(1);
            if (calls.size() == 2) context.addJobs(List.of(card(5L, "Dev")));
            return Map.of("total", calls.size() == 2 ? 1 : 0);
        }));
        when(llmClient.generate(any())).thenReturn(
                call("c1", "search_jobs", Map.of("provinces", List.of("Đà Lạt")), "sig-1"),
                call("c2", "search_jobs", Map.of(), "sig-2"));

        service.chat(request("Việc ở Đà Lạt", null));

        ArgumentCaptor<GenerateContentRequest> captor = ArgumentCaptor.forClass(GenerateContentRequest.class);
        verify(llmClient, times(2)).generate(captor.capture());
        List<LlmContent> second = captor.getAllValues().get(1).contents();
        assertEquals("sig-1", second.get(1).parts().get(0).thoughtSignature());
        assertEquals("c1", second.get(2).parts().get(0).functionResponse().id());
    }

    @Test
    void answersWithoutJobsWhenModelCallsNoTool() {
        AgentService service = service(tool("search_jobs", (args, context) -> Map.of()));
        when(llmClient.generate(any())).thenReturn(text("Chào bạn"));

        AgentChatResponse response = service.chat(request("Xin chào", null));

        assertTrue(response.jobs().isEmpty());
        String prompt = captureAnswer().userPrompt();
        assertFalse(prompt.contains("Job search results"));
        assertTrue(prompt.contains("No job search was run"));
    }

    @Test
    void attachedResumeMustBeOwnedAndUnlocksResumeTool() {
        AgentTool resumeTool = new FakeTool("match_jobs_for_resume", (args, context) -> Map.of()) {
            @Override
            public boolean isAvailable(AgentContext context) {
                return context.resume() != null;
            }
        };
        AgentService service = service(tool("search_jobs", (args, context) -> Map.of()), resumeTool);
        Resume resume = Resume.builder().id(3L).title("CV Java").build();
        when(resumeRepository.findByIdAndUser_Id(3L, 7L)).thenReturn(Optional.of(resume));
        when(profileResolver.resolve(resume)).thenReturn(new CandidateProfileResolver.Profile(3L, "CV Java",
                new JobMatchScorer.Candidate(List.of("Java"), "Backend", List.of(), "Hà Nội", 2.0, Set.of(), Set.of()),
                Set.of("JAVA")));
        when(llmClient.generate(any())).thenReturn(text("ok"));

        AgentChatResponse response = service.chat(request("Tìm việc theo CV", 3L));

        assertEquals(3L, response.resumeId());
        ArgumentCaptor<GenerateContentRequest> captor = ArgumentCaptor.forClass(GenerateContentRequest.class);
        verify(llmClient).generate(captor.capture());
        assertEquals(List.of("search_jobs", "match_jobs_for_resume"),
                captor.getValue().tools().get(0).functionDeclarations().stream().map(FunctionDeclaration::name).toList());
        assertTrue(captor.getValue().contents().get(0).text().contains("\"skills\":[\"Java\"]"));

        when(resumeRepository.findByIdAndUser_Id(9L, 7L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.chat(request("?", 9L)));
    }

    @Test
    void anonymousCallerCanChatButCannotAttachResume() {
        when(userService.getCurrentUserLogin()).thenThrow(new UnauthorizedException(ErrorMessage.COMMON_UNAUTHORIZED));
        AgentService service = service(tool("search_jobs", (args, context) -> Map.of()));
        when(llmClient.generate(any())).thenReturn(text("ok"));

        assertEquals("Có 1 việc phù hợp.", service.chat(request("Tìm việc Java", null)).reply());
        assertThrows(UnauthorizedException.class, () -> service.chat(request("Theo CV", 3L)));
        verify(resumeRepository, never()).findByIdAndUser_Id(any(), any());
    }

    @Test
    void resumeToolIsHiddenAndRejectedWithoutResume() {
        AgentTool resumeTool = new FakeTool("match_jobs_for_resume", (args, context) -> {
            throw new AssertionError("must not run");
        }) {
            @Override
            public boolean isAvailable(AgentContext context) {
                return context.resume() != null;
            }
        };
        AgentService service = service(tool("search_jobs", (args, context) -> Map.of()), resumeTool);
        when(llmClient.generate(any())).thenReturn(call("c1", "match_jobs_for_resume", Map.of(), null), text("ok"));

        service.chat(request("?", null));

        ArgumentCaptor<GenerateContentRequest> captor = ArgumentCaptor.forClass(GenerateContentRequest.class);
        verify(llmClient, times(2)).generate(captor.capture());
        assertEquals(1, captor.getAllValues().get(0).tools().get(0).functionDeclarations().size());
        assertEquals("Unknown function: match_jobs_for_resume", captor.getAllValues().get(1).contents().get(2)
                .parts().get(0).functionResponse().response().get("error"));
    }

    @Test
    void toolErrorsGoBackToModel() {
        AgentService service = service(tool("search_jobs", (args, context) -> {
            throw new IllegalArgumentException("bad args");
        }));
        when(llmClient.generate(any())).thenReturn(call("c1", "search_jobs", Map.of(), null), text("ok"));

        service.chat(request("?", null));

        ArgumentCaptor<GenerateContentRequest> captor = ArgumentCaptor.forClass(GenerateContentRequest.class);
        verify(llmClient, times(2)).generate(captor.capture());
        assertEquals("bad args", captor.getAllValues().get(1).contents().get(2).parts().get(0).functionResponse()
                .response().get("error"));
    }

    @Test
    void stopsCallingToolsAfterMaxStepsAndStillAnswers() {
        properties.setMaxSteps(2);
        AgentService service = service(tool("search_jobs", (args, context) -> Map.of("total", 0)));
        when(llmClient.generate(any())).thenReturn(call("c", "search_jobs", Map.of(), null));

        AgentChatResponse response = service.chat(request("?", null));

        verify(llmClient, times(2)).generate(any());
        assertEquals("Có 1 việc phù hợp.", response.reply());
    }

    @Test
    void historyIsTrimmedAndSentToBothSteps() {
        properties.setMaxHistoryMessages(2);
        AgentService service = service(tool("search_jobs", (args, context) -> Map.of()));
        when(llmClient.generate(any())).thenReturn(text("ok"));
        AgentChatRequest request = request("sau", null);
        request.setHistory(List.of(new ChatMessage("user", "cũ"), new ChatMessage("user", "trước"),
                new ChatMessage("assistant", "đáp")));

        service.chat(request);

        ArgumentCaptor<GenerateContentRequest> captor = ArgumentCaptor.forClass(GenerateContentRequest.class);
        verify(llmClient).generate(captor.capture());
        List<LlmContent> contents = captor.getValue().contents();
        assertEquals(List.of("trước", "đáp", "sau"), contents.stream().map(LlmContent::text).toList());
        assertEquals(LlmContent.ROLE_MODEL, contents.get(1).role());
        assertEquals(List.of("trước", "đáp"), captureAnswer().chatHistory().stream().map(ChatMessage::content).toList());
    }

    @Test
    void llmFailureBecomesServiceUnavailable() {
        AgentService service = service(tool("search_jobs", (args, context) -> Map.of()));
        when(llmClient.generate(any())).thenThrow(new LlmException("timeout"));

        assertThrows(ServiceUnavailableException.class, () -> service.chat(request("?", null)));
        verify(llmClient, never()).chatText(any());
    }

    @Test
    void loggedInUserStartsConversationAndMessagesAreSavedByEvent() {
        User user = User.builder().id(7L).build();
        when(userService.findCurrentUserLogin()).thenReturn(Optional.of(user));
        when(conversationService.start(eq(user), eq("Tìm việc Java"), any())).thenReturn(55L);
        AgentService service = service(tool("search_jobs", (args, context) -> {
            context.addJobs(List.of(card(101L, "Java Backend")));
            return Map.of("total", 1);
        }));
        when(llmClient.generate(any())).thenReturn(call("c1", "search_jobs", Map.of(), null));

        AgentChatResponse response = service.chat(request("Tìm việc Java", null));

        assertEquals(55L, response.conversationId());
        ArgumentCaptor<ConversationExchangedEvent> captor = ArgumentCaptor.forClass(ConversationExchangedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertEquals(55L, captor.getValue().conversationId());
        assertEquals("Tìm việc Java", captor.getValue().question());
        assertEquals("Có 1 việc phù hợp.", captor.getValue().reply());
        assertEquals(List.of(101L), captor.getValue().jobs().stream().map(job -> job.job().getId()).toList());
    }

    @Test
    void conversationIdLoadsHistoryFromServerAndIgnoresClientHistory() {
        properties.setMaxHistoryMessages(4);
        when(conversationService.recentHistory(55L, 4)).thenReturn(List.of(
                new ChatMessage("user", "Việc Java?"), new ChatMessage("assistant", "Có 1 việc.")));
        AgentService service = service(tool("search_jobs", (args, context) -> Map.of()));
        when(llmClient.generate(any())).thenReturn(text("ok"));
        AgentChatRequest request = request("Lương bao nhiêu?", null);
        request.setConversationId(55L);
        request.setHistory(List.of(new ChatMessage("user", "bỏ qua")));

        AgentChatResponse response = service.chat(request);

        assertEquals(55L, response.conversationId());
        assertEquals(List.of("Việc Java?", "Có 1 việc."),
                captureAnswer().chatHistory().stream().map(ChatMessage::content).toList());
        verify(conversationService, never()).start(any(), any(), any());
        verify(eventPublisher).publishEvent(any(ConversationExchangedEvent.class));
    }

    @Test
    void anonymousChatIsNotSaved() {
        AgentService service = service(tool("search_jobs", (args, context) -> Map.of()));
        when(llmClient.generate(any())).thenReturn(text("ok"));

        assertNull(service.chat(request("Xin chào", null)).conversationId());
        verify(conversationService, never()).start(any(), any(), any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void failedAnswerCreatesNoConversation() {
        when(userService.findCurrentUserLogin()).thenReturn(Optional.of(User.builder().id(7L).build()));
        AgentService service = service(tool("search_jobs", (args, context) -> Map.of()));
        when(llmClient.generate(any())).thenThrow(new LlmException("timeout"));

        assertThrows(ServiceUnavailableException.class, () -> service.chat(request("?", null)));
        verify(conversationService, never()).start(any(), any(), any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void jobsAreCappedAtTenAcrossToolCalls() {
        AgentService service = service(tool("search_jobs", (args, context) -> {
            context.addJobs(java.util.stream.LongStream.rangeClosed(1, 8).mapToObj(id -> card(id, "A" + id)).toList());
            context.addJobs(java.util.stream.LongStream.rangeClosed(5, 15).mapToObj(id -> card(id, "B" + id)).toList());
            return Map.of();
        }));
        when(llmClient.generate(any())).thenReturn(call("c1", "search_jobs", Map.of(), null));

        AgentChatResponse response = service.chat(request("?", null));

        assertEquals(List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L),
                response.jobs().stream().map(job -> job.job().getId()).toList());
    }

    @Test
    void askingForTemplateReturnsActionAndStopsCallingModel() {
        AgentService service = service(tool("request_resume_template", (args, context) -> {
            context.action(AgentAction.selectResumeTemplate());
            context.resumeStatus("Template picker is being shown.");
            return Map.of();
        }));
        when(llmClient.generate(any())).thenReturn(call("c1", "request_resume_template", Map.of(), null));

        AgentChatResponse response = service.chat(request("Tạo CV giúp tôi, tôi là dev Java", null));

        assertEquals(AgentActionType.SELECT_RESUME_TEMPLATE, response.action().type());
        verify(llmClient, times(1)).generate(any());
        verify(resumeService, never()).ensureCanCreate(any());
        assertTrue(captureAnswer().userPrompt().contains("CV creation status:\nTemplate picker is being shown."));
    }

    @Test
    void chosenTemplateForcesCreateResumeOnly() {
        AgentService service = service(tool("search_jobs", (args, context) -> Map.of()) ,
                new FakeTool("create_resume", (args, context) -> {
                    context.action(AgentAction.resumeCreated(12L, "CV Java"));
                    context.resumeStatus("Created.");
                    return Map.of();
                }) {
                    @Override
                    public boolean isAvailable(AgentContext context) {
                        return context.creatingResume();
                    }
                });
        when(llmClient.generate(any())).thenReturn(call("c1", "create_resume", Map.of(), null));
        AgentChatRequest chosen = request("Tôi chọn mẫu này", null);
        chosen.setTemplateRevisionId(5L);

        AgentChatResponse response = service.chat(chosen);

        verify(resumeService).ensureCanCreate(5L);
        ArgumentCaptor<GenerateContentRequest> captor = ArgumentCaptor.forClass(GenerateContentRequest.class);
        verify(llmClient, times(1)).generate(captor.capture());
        assertEquals(FunctionCallingMode.ANY, captor.getValue().toolConfig().functionCallingConfig().mode());
        assertEquals(AgentActionType.RESUME_CREATED, response.action().type());
        assertEquals(12L, response.action().resumeId());
    }

    @Test
    void chosenTemplateWithoutToolCallNeverClaimsCreated() {
        AgentService service = service(new FakeTool("create_resume", (args, context) -> Map.of()));
        when(llmClient.generate(any())).thenReturn(text("Đã nhận"));
        AgentChatRequest chosen = request("Tôi chọn mẫu này", null);
        chosen.setTemplateRevisionId(5L);

        AgentChatResponse response = service.chat(chosen);

        assertNull(response.action());
        assertTrue(captureAnswer().userPrompt().contains("Not created"));
    }

    @Test
    void invalidTemplateFailsBeforeCallingModel() {
        AgentService service = service(tool("search_jobs", (args, context) -> Map.of()));
        org.mockito.Mockito.doThrow(new org.backend.common.exception.BadRequestException(ErrorMessage.RESUME_TEMPLATE_NOT_FOUND))
                .when(resumeService).ensureCanCreate(5L);
        AgentChatRequest chosen = request("Tôi chọn mẫu này", null);
        chosen.setTemplateRevisionId(5L);

        assertThrows(org.backend.common.exception.BadRequestException.class, () -> service.chat(chosen));
        verify(llmClient, never()).generate(any());
    }

    private ChatTextRequest captureAnswer() {
        ArgumentCaptor<ChatTextRequest> captor = ArgumentCaptor.forClass(ChatTextRequest.class);
        verify(llmClient).chatText(captor.capture());
        return captor.getValue();
    }

    private AgentService service(AgentTool... tools) {
        Map<String, Object> beans = new LinkedHashMap<>();
        for (AgentTool tool : tools) {
            beans.put(tool.name(), tool);
        }
        AgentToolRegistry registry = new AgentToolRegistry(
                new StaticListableBeanFactory(beans).getBeanProvider(AgentTool.class));
        return new AgentServiceImpl(llmClient, registry, properties, new ObjectMapper(), resumeRepository, resumeService,
                profileResolver, userService, conversationService, eventPublisher);
    }

    private static AgentChatRequest request(String message, Long resumeId) {
        AgentChatRequest request = new AgentChatRequest();
        request.setMessage(message);
        request.setResumeId(resumeId);
        return request;
    }

    private static HomeJobResponse card(Long id, String title) {
        return new HomeJobResponse(EmployerPostResponse.builder().id(id).title(title).build(), false, null,
                List.of());
    }

    private static AgentTool tool(String name, BiFunction<Map<String, Object>, AgentContext, Object> body) {
        return new FakeTool(name, body);
    }

    private static class FakeTool implements AgentTool {
        private final String name;
        private final BiFunction<Map<String, Object>, AgentContext, Object> body;

        FakeTool(String name, BiFunction<Map<String, Object>, AgentContext, Object> body) {
            this.name = name;
            this.body = body;
        }

        @Override
        public FunctionDeclaration declaration() {
            return new FunctionDeclaration(name, name, null);
        }

        @Override
        public Object execute(Map<String, Object> args, AgentContext context) {
            return body.apply(args, context);
        }
    }

    private static GenerateContentResponse call(String id, String name, Map<String, Object> args, String signature) {
        return response(new Part(null, null, new FunctionCall(id, name, args), null, signature));
    }

    private static GenerateContentResponse text(String text) {
        return response(Part.text(text));
    }

    private static GenerateContentResponse response(Part part) {
        LlmContent content = new LlmContent(LlmContent.ROLE_MODEL, List.of(part));
        return new GenerateContentResponse(List.of(new GenerateContentResponse.Candidate(content, "STOP", null, 0)),
                null, "test", null);
    }
}
