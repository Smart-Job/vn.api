package org.backend.agent.service;

import org.backend.agent.dto.request.AgentChatRequest;
import org.backend.agent.dto.response.AgentChatResponse;

public interface AgentService {

    AgentChatResponse chat(AgentChatRequest request);
}
