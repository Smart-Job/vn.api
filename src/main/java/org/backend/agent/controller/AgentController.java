package org.backend.agent.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.agent.dto.request.AgentChatRequest;
import org.backend.agent.dto.request.ConversationFilterRequest;
import org.backend.agent.dto.response.AgentChatResponse;
import org.backend.agent.dto.response.ConversationDetailResponse;
import org.backend.agent.dto.response.ConversationResponse;
import org.backend.agent.service.AgentService;
import org.backend.agent.service.ConversationService;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/agent")
@Tag(name = "[Public] [Agent] APIs", description = "AI job assistant endpoints")
public class AgentController {

    private final AgentService agentService;
    private final ConversationService conversationService;

    @Operation(summary = "Chat with the job assistant",
            description = "Public: answers a job question from open posts (at most 10 jobs), no token needed. "
                    + "Logged in: the turn is saved to a conversation; send back the returned conversationId to "
                    + "continue it, the server loads its history (404 if not the caller's). Without a token nothing "
                    + "is saved and history holds earlier messages (role user/assistant), oldest first. resumeId "
                    + "(optional) attaches one of the caller's CVs; it requires a token (401 without).")
    @PostMapping("/chat")
    public ResponseEntity<ApiResponse<AgentChatResponse>> chat(@Valid @RequestBody AgentChatRequest request) {
        return ResponseEntity.ok(ApiResponse.success(agentService.chat(request), "AGENT_CHAT_SUCCESS"));
    }

    @Operation(summary = "List the caller's conversations",
            description = "Requires a token. Most recently active first; keyword filters by title.")
    @PostMapping("/conversations/search")
    public ResponseEntity<ApiResponse<PageResponse<ConversationResponse>>> searchConversations(
            @Valid @RequestBody(required = false) ConversationFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(conversationService.search(request),
                "AGENT_CONVERSATION_LIST_SUCCESS"));
    }

    @Operation(summary = "Get the caller's latest conversation",
            description = "Requires a token. The most recently active conversation with all its messages; "
                    + "data is null if the caller has none yet.")
    @GetMapping("/conversations/latest")
    public ResponseEntity<ApiResponse<ConversationDetailResponse>> latestConversation() {
        return ResponseEntity.ok(ApiResponse.success(conversationService.latest(),
                "AGENT_CONVERSATION_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Get one of the caller's conversations",
            description = "Requires a token. All messages oldest first; 404 if it is not the caller's.")
    @GetMapping("/conversations/{id}")
    public ResponseEntity<ApiResponse<ConversationDetailResponse>> getConversation(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(conversationService.get(id),
                "AGENT_CONVERSATION_DETAIL_SUCCESS"));
    }
}
