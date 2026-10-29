package org.backend.agent.tool;

import org.backend.agent.llm.dto.GenerateContentRequest.FunctionDeclaration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class AgentToolRegistry {

    private final Map<String, AgentTool> tools = new LinkedHashMap<>();

    public AgentToolRegistry(ObjectProvider<AgentTool> tools) {
        for (AgentTool tool : tools.orderedStream().toList()) {
            if (this.tools.putIfAbsent(tool.name(), tool) != null) {
                throw new IllegalStateException("Duplicate agent tool name: " + tool.name());
            }
        }
    }

    public List<FunctionDeclaration> declarations(AgentContext context) {
        return tools.values().stream().filter(tool -> tool.isAvailable(context)).map(AgentTool::declaration).toList();
    }

    /** Tool không khai báo cho lượt này coi như không tồn tại, kể cả khi model tự bịa tên. */
    public Optional<AgentTool> find(String name, AgentContext context) {
        return Optional.ofNullable(tools.get(name)).filter(tool -> tool.isAvailable(context));
    }
}
