package org.backend.agent.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.agent.dto.request.AgentChatRequest;
import org.backend.agent.dto.response.AgentChatResponse;
import org.backend.agent.service.AgentService;
import org.backend.common.response.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/agent")
@PreAuthorize("hasRole('JOB_SEEKER')")
@Tag(name = "[Job Seeker] [Agent] APIs", description = "AI job assistant endpoints")
public class AgentController {

    private final AgentService agentService;

    @Operation(summary = "Chat with the job assistant",
            description = "Answers a job question from open posts. resumeId (optional) attaches one of the caller's CVs "
                    + "so jobs are matched to it. history holds earlier messages (role user/assistant), oldest first.")
    @PostMapping("/chat")
    public ResponseEntity<ApiResponse<AgentChatResponse>> chat(@Valid @RequestBody AgentChatRequest request) {
        return ResponseEntity.ok(ApiResponse.success(agentService.chat(request), "AGENT_CHAT_SUCCESS"));
    }
}
